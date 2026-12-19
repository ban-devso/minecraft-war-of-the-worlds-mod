package ru.ban.wotw.entity;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import ru.ban.wotw.WotwItems;
import ru.ban.wotw.item.ShellItem;
import ru.ban.wotw.world.BlockEditBudget;

/**
 * Снаряд полевой пушки. Фугас бьёт прямым попаданием и взрывается (блоки —
 * только при mobGriefing). Шрапнель рвётся с дистанционной трубкой рядом с
 * целью и сечёт всё вокруг, в том числе каждую часть машины.
 */
public class ShellEntity extends ThrowableItemProjectile {
    public static final double GRAVITY = 0.05;

    private static final float DIRECT_DAMAGE = 50.0f;
    private static final float EXPLOSION_POWER = 2.5f;
    private static final double FUSE_DISTANCE = 5.0;
    private static final double BURST_RADIUS = 7.0;
    private static final float BURST_DAMAGE = 14.0f;
    private static final int BURST_SPARKS = 80;

    public ShellEntity(EntityType<? extends ShellEntity> type, Level level) {
        super(type, level);
    }

    public ShellEntity(EntityType<? extends ShellEntity> type, LivingEntity gunner, Vec3 from, ShellItem.Kind kind,
                       Level level) {
        super(type, gunner, level);
        setPos(from);
        setItem(new ItemStack(kind == ShellItem.Kind.SHRAPNEL ? WotwItems.SHRAPNEL_SHELL.get()
                : WotwItems.HE_SHELL.get()));
    }

    public ShellItem.Kind kind() {
        return getItem().getItem() instanceof ShellItem shell ? shell.kind() : ShellItem.Kind.HIGH_EXPLOSIVE;
    }

    @Override
    protected Item getDefaultItem() {
        return WotwItems.HE_SHELL.get();
    }

    @Override
    protected double getDefaultGravity() {
        return GRAVITY;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            level().addParticle(ParticleTypes.SMOKE, getX(), getY(), getZ(), 0.0, 0.0, 0.0);
            return;
        }
        if (!isRemoved() && kind() == ShellItem.Kind.SHRAPNEL && nearTarget()) {
            burst((ServerLevel) level(), position());
        }
    }

    /** Дистанционная трубка: рядом живое (не стрелок) или часть машины. */
    private boolean nearTarget() {
        AABB zone = getBoundingBox().inflate(FUSE_DISTANCE);
        return !level().getEntities(this, zone, this::isTarget).isEmpty();
    }

    private boolean isTarget(Entity entity) {
        if (entity == getOwner() || entity instanceof FieldGunEntity) {
            return false;
        }
        return entity instanceof TripodPart || entity instanceof LivingEntity living && living.isAlive();
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        return !(target instanceof FieldGunEntity) && super.canHitEntity(target);
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        if (kind() == ShellItem.Kind.HIGH_EXPLOSIVE && !level().isClientSide) {
            result.getEntity().hurt(damageSources().thrown(this, getOwner()), DIRECT_DAMAGE);
        }
    }

    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (!(level() instanceof ServerLevel server) || isRemoved()) {
            return;
        }
        Vec3 at = result.getLocation();
        if (kind() == ShellItem.Kind.SHRAPNEL) {
            burst(server, at);
            return;
        }
        Level.ExplosionInteraction blocks = BlockEditBudget.mayGrief(server, getOwner())
                ? Level.ExplosionInteraction.TNT : Level.ExplosionInteraction.NONE;
        server.explode(this, at.x, at.y, at.z, EXPLOSION_POWER, blocks);
        discard();
    }

    /** Разрыв шрапнели: урон всем в радиусе с убыванием к краю, по каждой части машины отдельно. */
    private void burst(ServerLevel level, Vec3 at) {
        AABB zone = new AABB(at, at).inflate(BURST_RADIUS);
        for (Entity entity : level.getEntities(this, zone, this::isTarget)) {
            // До ближайшей точки части: колпак широкий, от центра взрыватель срабатывал вне радиуса
            double distance = Math.sqrt(entity.getBoundingBox().distanceToSqr(at));
            if (distance > BURST_RADIUS) {
                continue;
            }
            float falloff = (float) (1.0 - 0.6 * distance / BURST_RADIUS);
            entity.hurt(damageSources().thrown(this, getOwner()), BURST_DAMAGE * falloff);
        }
        level.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, BURST_SPARKS, 1.5, 1.5, 1.5, 0.6);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y, at.z, 12, 0.6, 0.6, 0.6, 0.05);
        level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y, at.z, 1, 0.0, 0.0, 0.0, 0.0);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), getSoundSource(), 3.0f, 1.5f);
        discard();
    }
}
