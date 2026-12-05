package ru.ban.wotw.entity;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Боевая машина марсиан. На M0 — неподвижная заглушка: основной bbox
 * маленький, попадания по частям появятся вместе с PartEntity на M1.
 */
public class TripodEntity extends PathfinderMob implements GeoEntity {
    public static final float WIDTH = 2.0f;
    public static final float HEIGHT = 4.0f;

    /** Модель в масштабе 1:3 даёт ~30 блоков, радиус стоп ~7. */
    private static final double RENDER_HEIGHT = 30.0;
    private static final double RENDER_RADIUS = 9.0;
    private static final double RENDER_DISTANCE_BLOCKS = 256.0;

    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.tripod.idle");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public TripodEntity(EntityType<? extends TripodEntity> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 600.0)
                .add(Attributes.ARMOR, 10.0)
                .add(Attributes.MOVEMENT_SPEED, 0.25)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.FOLLOW_RANGE, 64.0);
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox()
                .inflate(RENDER_RADIUS, 0.0, RENDER_RADIUS)
                .expandTowards(0.0, RENDER_HEIGHT - HEIGHT, 0.0);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        double max = RENDER_DISTANCE_BLOCKS * getViewScale();
        return distance < max * max;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "idle", 10, state -> state.setAndContinue(IDLE)));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
