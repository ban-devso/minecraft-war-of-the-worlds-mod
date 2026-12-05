package ru.ban.wotw.entity;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import ru.ban.wotw.WotwItems;
import ru.ban.wotw.weapon.BlackSmokeManager;

/** Канистра чёрного дыма: летит по дуге и при ударе выпускает облако. */
public class SmokeCanisterEntity extends ThrowableItemProjectile {
    public static final double GRAVITY = 0.05;

    public SmokeCanisterEntity(EntityType<? extends SmokeCanisterEntity> type, Level level) {
        super(type, level);
    }

    public SmokeCanisterEntity(EntityType<? extends SmokeCanisterEntity> type, LivingEntity shooter, Vec3 from,
                               Level level) {
        super(type, shooter, level);
        setPos(from);
    }

    @Override
    protected Item getDefaultItem() {
        return WotwItems.SMOKE_CANISTER.get();
    }

    @Override
    protected double getDefaultGravity() {
        return GRAVITY;
    }

    /** Машины (и свои, и чужие) канистру не останавливают: она вылетает из трубы между ног. */
    @Override
    protected boolean canHitEntity(Entity target) {
        return !(target instanceof TripodEntity) && !(target instanceof TripodPart) && super.canHitEntity(target);
    }

    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (level() instanceof ServerLevel server) {
            BlackSmokeManager.release(server, result.getLocation(), getOwner());
            discard();
        }
    }
}
