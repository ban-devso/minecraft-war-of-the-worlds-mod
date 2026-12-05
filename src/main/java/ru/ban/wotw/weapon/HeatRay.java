package ru.ban.wotw.weapon;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;
import ru.ban.wotw.WotwDamageTypes;
import ru.ban.wotw.config.WotwConfig;
import ru.ban.wotw.world.BlockEditBudget;

/**
 * Тепловой луч (сервер). Зарядка, затем непрерывный луч от дула к точке
 * прицела: урон и поджог сущностей, плавка и поджог блоков в точке попадания.
 */
public final class HeatRay {
    public enum State {
        IDLE, CHARGING, FIRING
    }

    /** Хозяин луча: даёт дуло и решает, кого не задевать. */
    public interface Owner {
        Entity shooter();

        Vec3 muzzle();
    }

    private static final int FIRE_SECONDS = 5;
    private static final int BLOCK_EDITS_PER_BEAM = 2;
    private static final double ENTITY_SEARCH_MARGIN = 1.0;
    private static final int SOUND_INTERVAL = 20;

    private final Owner owner;
    private State state = State.IDLE;
    private int stateTicks;
    private int remainingTicks;
    private Entity target;
    private Vec3 aimPoint;
    private Vec3 beamEnd = Vec3.ZERO;

    public HeatRay(Owner owner) {
        this.owner = owner;
    }

    public State state() {
        return state;
    }

    public Vec3 beamEnd() {
        return beamEnd;
    }

    /** Точка прицела для поворота колпака; {@code null}, если луч не нацелен. */
    public Vec3 aim() {
        if (target != null) {
            return target.getBoundingBox().getCenter();
        }
        return aimPoint;
    }

    public void aimAt(Entity entity, int ticks) {
        target = entity;
        aimPoint = null;
        remainingTicks = ticks;
    }

    public void aimAt(Vec3 point, int ticks) {
        target = null;
        aimPoint = point;
        remainingTicks = ticks;
    }

    public void stop() {
        target = null;
        aimPoint = null;
        state = State.IDLE;
    }

    /** @param aimed колпак развёрнут к цели; стрелять можно только тогда */
    public void tick(ServerLevel level, boolean aimed) {
        Vec3 aim = aim();
        if (aim == null || remainingTicks-- <= 0 || (target != null && !target.isAlive())) {
            stop();
            return;
        }
        if (state == State.IDLE) {
            setState(State.CHARGING);
        }
        stateTicks++;
        if (state == State.CHARGING) {
            if (stateTicks >= WotwConfig.HEAT_RAY_CHARGE_TICKS.get() && aimed) {
                setState(State.FIRING);
            }
            return;
        }
        fire(level, owner.muzzle(), aim);
    }

    private void setState(State next) {
        state = next;
        stateTicks = 0;
    }

    private void fire(ServerLevel level, Vec3 muzzle, Vec3 aim) {
        Vec3 dir = aim.subtract(muzzle).normalize();
        beamEnd = shoot(level, owner.shooter(), muzzle, dir, WotwConfig.HEAT_RAY_RANGE.get(),
                WotwConfig.HEAT_RAY_DAMAGE.get().floatValue());
        if (stateTicks % SOUND_INTERVAL == 1) {
            level.playSound(null, beamEnd.x, beamEnd.y, beamEnd.z, SoundEvents.FIRECHARGE_USE,
                    SoundSource.HOSTILE, 1.5f, 0.6f);
        }
    }

    /**
     * Один тик луча: до первого существа или блока на дальности range. Существо
     * горит и получает урон, блок плавится по правилам луча (бюджет и mobGriefing).
     * @return точка, где луч остановился
     */
    public static Vec3 shoot(ServerLevel level, Entity self, Vec3 from, Vec3 dir, double range, float damage) {
        Vec3 end = from.add(dir.scale(range));
        BlockHitResult blockHit = level.clip(new ClipContext(from, end, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.ANY, self));
        Vec3 blockEnd = blockHit.getType() == HitResult.Type.MISS ? end : blockHit.getLocation();
        AABB sweep = new AABB(from, blockEnd).inflate(ENTITY_SEARCH_MARGIN);
        EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(level, self, from, blockEnd, sweep,
                e -> e.isAlive() && e.isPickable() && !isOwnPart(e, self));
        if (entityHit != null) {
            burn(level, entityHit.getEntity(), self, damage);
            return entityHit.getLocation();
        }
        if (blockHit.getType() == HitResult.Type.BLOCK) {
            scorch(level, blockHit, self);
        }
        return blockEnd;
    }

    private static boolean isOwnPart(Entity e, Entity self) {
        // Своя машина, её части и те, кто в ней (пилот, пленники), лучом не задеваются
        return e == self || (e instanceof PartEntity<?> part && part.getParent() == self) || e.getVehicle() == self;
    }

    private static void burn(ServerLevel level, Entity victim, Entity self, float damage) {
        Entity hurtTarget = victim instanceof PartEntity<?> part ? part.getParent() : victim;
        hurtTarget.igniteForSeconds(FIRE_SECONDS);
        victim.hurt(level.damageSources().source(WotwDamageTypes.HEAT_RAY, self), damage);
    }

    /** Действие на блок в точке попадания и соседей, в пределах бюджета. */
    private static void scorch(ServerLevel level, BlockHitResult hit, Entity self) {
        BlockPos center = hit.getBlockPos();
        int edits = 0;
        for (BlockPos pos : new BlockPos[] {center, center.relative(hit.getDirection().getOpposite()),
                center.above(), center.below()}) {
            if (edits >= BLOCK_EDITS_PER_BEAM) {
                return;
            }
            if (affect(level, pos, hit.getDirection(), self)) {
                edits++;
            }
        }
    }

    private static boolean affect(ServerLevel level, BlockPos pos, Direction face, Entity self) {
        BlockState state = level.getBlockState(pos);
        BlockState result = transform(level, pos, state);
        if (result != null) {
            if (!BlockEditBudget.tryConsume(level, self)) {
                return false;
            }
            level.setBlockAndUpdate(pos, result);
            level.sendParticles(ParticleTypes.CLOUD, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5,
                    4, 0.3, 0.2, 0.3, 0.02);
            return true;
        }
        if (state.isFlammable(level, pos, face)) {
            BlockPos firePos = pos.relative(face);
            if (level.isEmptyBlock(firePos) && BlockEditBudget.tryConsume(level, self)) {
                level.setBlockAndUpdate(firePos, BaseFireBlock.getState(level, firePos));
                return true;
            }
        }
        return false;
    }

    /** Во что превращается блок под лучом; {@code null} — не меняется. */
    private static BlockState transform(ServerLevel level, BlockPos pos, BlockState state) {
        if (state.is(Blocks.WATER) && state.getFluidState().is(FluidTags.WATER)) {
            return Blocks.AIR.defaultBlockState();
        }
        if (state.is(BlockTags.SAND)) {
            return Blocks.GLASS.defaultBlockState();
        }
        if (state.is(BlockTags.SNOW) || state.is(Blocks.SNOW) || state.is(Blocks.POWDER_SNOW)) {
            return Blocks.AIR.defaultBlockState();
        }
        if (state.is(BlockTags.ICE)) {
            return Blocks.WATER.defaultBlockState();
        }
        if (WotwConfig.HEAT_RAY_MELTS_STONE.get() && state.is(BlockTags.BASE_STONE_OVERWORLD)) {
            return Blocks.MAGMA_BLOCK.defaultBlockState();
        }
        return null;
    }
}
