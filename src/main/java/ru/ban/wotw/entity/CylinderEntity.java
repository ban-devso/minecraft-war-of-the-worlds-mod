package ru.ban.wotw.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import ru.ban.wotw.WotwEntities;
import ru.ban.wotw.config.WotwConfig;
import ru.ban.wotw.world.BlockEditBudget;
import ru.ban.wotw.world.CraterGenerator;

/**
 * Марсианский цилиндр. Падает с зелёным следом, при ударе роет кратер (постепенно,
 * только при mobGriefing), остывает, светясь от жара, отвинчивает крышку, и
 * после сборки из ямы выходит триножник. Марсиане и сборка ими — следующим шагом M4.
 */
public class CylinderEntity extends Entity {
    public enum State {
        FALLING, COOLING, UNSCREWING, OPEN, DONE
    }

    /** Радиус и длина — как в tools/model/gen_cylinder.py (64 и 192 px). */
    public static final double RADIUS = 4.0;
    public static final double LENGTH = 12.0;
    private static final int FALL_TICKS = 120;
    private static final double FALL_HEIGHT = 220.0;
    /** Разбег по горизонтали: старт должен быть в тикающих чанках у игрока, иначе цилиндр замрёт. */
    private static final double FALL_RUN = 90.0;
    private static final float REST_PITCH = 25.0f;
    private static final DustParticleOptions GREEN_TRAIL = new DustParticleOptions(new Vector3f(0.4f, 1.0f, 0.5f), 4.0f);

    private static final EntityDataAccessor<Byte> DATA_STATE =
            SynchedEntityData.defineId(CylinderEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Float> DATA_PROGRESS =
            SynchedEntityData.defineId(CylinderEntity.class, EntityDataSerializers.FLOAT);

    private Vec3 target;
    private int stateTicks;
    private CraterGenerator crater;
    private boolean craterDone;

    public CylinderEntity(EntityType<? extends CylinderEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    /** Запускает цилиндр к точке на земле: прилетает сбоку сверху за 6 секунд. */
    public static CylinderEntity launch(ServerLevel level, BlockPos at) {
        int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ());
        Vec3 target = new Vec3(at.getX() + 0.5, ground, at.getZ() + 0.5);
        double angle = level.random.nextDouble() * Mth.TWO_PI;
        Vec3 start = target.add(Math.cos(angle) * FALL_RUN, FALL_HEIGHT, Math.sin(angle) * FALL_RUN);
        CylinderEntity cylinder = WotwEntities.CYLINDER.get().create(level);
        if (cylinder == null) {
            return null;
        }
        cylinder.target = target;
        Vec3 velocity = target.subtract(start).scale(1.0 / FALL_TICKS);
        cylinder.moveTo(start.x, start.y, start.z, yawOf(velocity), pitchOf(velocity));
        cylinder.setDeltaMovement(velocity);
        level.addFreshEntity(cylinder);
        return cylinder;
    }

    private static float yawOf(Vec3 v) {
        return (float) (Mth.atan2(-v.x, v.z) * Mth.RAD_TO_DEG);
    }

    private static float pitchOf(Vec3 v) {
        return (float) (-Mth.atan2(v.y, v.horizontalDistance()) * Mth.RAD_TO_DEG);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_STATE, (byte) State.FALLING.ordinal());
        builder.define(DATA_PROGRESS, 0.0f);
    }

    public State state() {
        return State.values()[entityData.get(DATA_STATE)];
    }

    /** Доля текущего состояния 0…1 (остывание, вскрытие, сборка). */
    public float progress() {
        return entityData.get(DATA_PROGRESS);
    }

    /** Накал корпуса 0…1: в полёте и сразу после удара раскалён, потом остывает. */
    public float heat() {
        return switch (state()) {
            case FALLING -> 1.0f;
            case COOLING -> (float) Math.pow(1.0f - progress(), 0.7);
            default -> 0.0f;
        };
    }

    @Override
    public void tick() {
        super.tick();
        if (level() instanceof ServerLevel server) {
            tickServer(server);
        } else {
            tickClient();
        }
    }

    private void tickServer(ServerLevel level) {
        stateTicks++;
        switch (state()) {
            case FALLING -> {
                if (target == null) {
                    target = position();
                }
                Vec3 next = position().add(getDeltaMovement());
                if (next.y <= target.y + RADIUS || stateTicks > FALL_TICKS * 2) {
                    impact(level);
                } else {
                    setPos(next);
                }
            }
            case COOLING -> {
                digCrater(level);
                advance(WotwConfig.CYLINDER_COOL_TICKS.get(), State.UNSCREWING);
            }
            case UNSCREWING -> {
                if (stateTicks % 20 == 0) {
                    level.playSound(null, BlockPos.containing(lidPosition()), SoundEvents.GRINDSTONE_USE, SoundSource.HOSTILE, 2.0f, 0.4f);
                }
                if (advance(WotwConfig.CYLINDER_UNSCREW_TICKS.get(), State.OPEN)) {
                    level.playSound(null, BlockPos.containing(lidPosition()), SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 3.0f, 0.5f);
                }
            }
            case OPEN -> {
                if (advance(WotwConfig.ASSEMBLY_TICKS.get(), State.DONE)) {
                    emergeTripod(level);
                }
            }
            case DONE -> {
            }
        }
    }

    /** Продвигает текущее состояние; true — перешли в следующее. */
    private boolean advance(int duration, State next) {
        entityData.set(DATA_PROGRESS, Mth.clamp((float) stateTicks / duration, 0.0f, 1.0f));
        if (stateTicks < duration) {
            return false;
        }
        setState(next);
        return true;
    }

    private void setState(State next) {
        entityData.set(DATA_STATE, (byte) next.ordinal());
        entityData.set(DATA_PROGRESS, 0.0f);
        stateTicks = 0;
    }

    /** Отладка: сразу к следующему состоянию. */
    public void skipState() {
        stateTicks = Integer.MAX_VALUE / 2;
    }

    private void impact(ServerLevel level) {
        int radius = WotwConfig.CRATER_RADIUS.get();
        int depth = Math.max(3, Math.round(radius * 0.45f));
        // Цилиндр ложится наклонно, наполовину в грунте посреди воронки
        setPos(target.x, target.y - depth + RADIUS * 0.55, target.z);
        setXRot(REST_PITCH);
        setDeltaMovement(Vec3.ZERO);
        if (BlockEditBudget.mayGrief(level, this)) {
            crater = new CraterGenerator(level, BlockPos.containing(target).below(), radius, depth, random);
        } else {
            craterDone = true;
        }
        level.playSound(null, target.x, target.y, target.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE,
                16.0f, 0.5f);
        level.playSound(null, target.x, target.y, target.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.HOSTILE,
                16.0f, 0.6f);
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, target.x, target.y + 1.0, target.z, 3, 3.0, 1.0, 3.0, 0.0);
        level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, target.x, target.y + 2.0, target.z, 60, 6.0, 2.0, 6.0,
                0.05);
        setState(State.COOLING);
    }

    private void digCrater(ServerLevel level) {
        if (craterDone) {
            return;
        }
        if (crater == null) {
            craterDone = true;
            return;
        }
        craterDone = crater.tick(level, WotwConfig.CRATER_BLOCKS_PER_TICK.get());
    }

    private void emergeTripod(ServerLevel level) {
        TripodEntity tripod = WotwEntities.TRIPOD.get().create(level);
        if (tripod == null) {
            return;
        }
        Vec3 pos = target != null ? target : position();
        tripod.moveTo(pos.x, pos.y, pos.z, getYRot(), 0.0f);
        level.addFreshEntity(tripod);
        tripod.hoot();
    }

    public Vec3 lidPosition() {
        Vec3 axis = Vec3.directionFromRotation(getXRot(), getYRot());
        return position().add(0.0, RADIUS, 0.0).subtract(axis.scale(LENGTH * 0.5));
    }

    private void tickClient() {
        State state = state();
        Vec3 centre = position().add(0.0, RADIUS, 0.0);
        if (state == State.FALLING) {
            Vec3 back = getDeltaMovement().normalize().scale(-1.0);
            for (int i = 0; i < 6; i++) {
                Vec3 p = centre.add(back.scale(i * 3.0)).add(random.nextGaussian(), random.nextGaussian(),
                        random.nextGaussian());
                level().addAlwaysVisibleParticle(GREEN_TRAIL, true, p.x, p.y, p.z, 0.0, 0.0, 0.0);
            }
            level().addAlwaysVisibleParticle(ParticleTypes.LARGE_SMOKE, true, centre.x, centre.y, centre.z,
                    back.x * 0.2, back.y * 0.2, back.z * 0.2);
            level().addParticle(ParticleTypes.FLAME, centre.x, centre.y, centre.z, 0.0, 0.0, 0.0);
        } else if (state == State.COOLING && random.nextFloat() < 0.3f + heat()) {
            Vec3 p = centre.add(random.nextGaussian() * RADIUS, RADIUS * 0.6, random.nextGaussian() * RADIUS);
            level().addAlwaysVisibleParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, p.x, p.y, p.z, 0.0, 0.04, 0.0);
            if (random.nextFloat() < heat() * 0.3f) {
                level().addParticle(ParticleTypes.LAVA, p.x, p.y, p.z, 0.0, 0.0, 0.0);
            }
        } else if (state == State.UNSCREWING && random.nextFloat() < 0.5f) {
            Vec3 lid = lidPosition();
            level().addParticle(ParticleTypes.CRIT, lid.x + random.nextGaussian() * 2.5, lid.y + random.nextGaussian()
                    * 2.5, lid.z + random.nextGaussian() * 2.5, 0.0, 0.05, 0.0);
        }
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(LENGTH, LENGTH, LENGTH);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 512.0 * 512.0;
    }

    @Override
    public boolean canBeCollidedWith() {
        return state() != State.FALLING;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        entityData.set(DATA_STATE, tag.getByte("State"));
        stateTicks = tag.getInt("StateTicks");
        craterDone = tag.getBoolean("CraterDone") || state() != State.COOLING;
        if (tag.contains("TargetX")) {
            target = new Vec3(tag.getDouble("TargetX"), tag.getDouble("TargetY"), tag.getDouble("TargetZ"));
        }
        if (!craterDone && target != null && level() instanceof ServerLevel server) {
            int radius = WotwConfig.CRATER_RADIUS.get();
            crater = new CraterGenerator(server, BlockPos.containing(target).below(), radius,
                    Math.max(3, Math.round(radius * 0.45f)), random);
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putByte("State", entityData.get(DATA_STATE));
        tag.putInt("StateTicks", stateTicks);
        tag.putBoolean("CraterDone", craterDone);
        if (target != null) {
            tag.putDouble("TargetX", target.x);
            tag.putDouble("TargetY", target.y);
            tag.putDouble("TargetZ", target.z);
        }
    }

    @Override
    public boolean shouldBeSaved() {
        return state() != State.FALLING && super.shouldBeSaved();
    }
}
