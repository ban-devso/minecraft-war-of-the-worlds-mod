package ru.ban.wotw.entity;

import java.util.ArrayList;
import java.util.List;

import org.joml.Vector3d;
import org.joml.Vector3f;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;
import ru.ban.wotw.config.WotwConfig;
import ru.ban.wotw.entity.ai.StrideNavigation;
import ru.ban.wotw.entity.ai.StrideWanderGoal;
import ru.ban.wotw.entity.tripod.LegSolver;
import ru.ban.wotw.entity.tripod.TripodDamage;
import ru.ban.wotw.entity.tripod.TripodGeometry;
import ru.ban.wotw.entity.tripod.TripodLegs;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Боевая машина марсиан. Сервер ведёт походку и навигацию, клиент по
 * синхронизированным стопам решает IK ног. Основной bbox маленький и
 * не коллизионный: попадания принимают части {@link TripodPart}.
 */
public class TripodEntity extends PathfinderMob implements GeoEntity {
    public static final float WIDTH = 2.0f;
    public static final float HEIGHT = 4.0f;

    private static final double RENDER_HEIGHT = 33.0;
    private static final double RENDER_RADIUS = 20.0;
    private static final double RENDER_DISTANCE_BLOCKS = 256.0;
    private static final float TURN_RATE = 2.5f;
    private static final double TICKS_PER_SECOND = 20.0;

    private static final int THIGH_PARTS = 3;
    private static final int SHIN_PARTS = 4;
    private static final float THIGH_PART_SIZE = 1.6f;
    private static final float KNEE_PART_SIZE = 2.2f;
    private static final float SHIN_PART_SIZE = 1.4f;

    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.tripod.idle");

    private static final List<EntityDataAccessor<Vector3f>> DATA_FEET = List.of(
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.VECTOR3),
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.VECTOR3),
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.VECTOR3));
    private static final EntityDataAccessor<Boolean> DATA_LEGS_READY =
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Byte> DATA_STEP_LEG =
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Float> DATA_STEP_PROGRESS =
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.FLOAT);

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private final TripodLegs legs = new TripodLegs();
    private final TripodDamage damage = new TripodDamage();
    private final StrideNavigation stride;
    private final TripodPart[] parts;
    private final TripodPart hoodPart;
    private final TripodPart bodyPart;
    private final TripodPart[][] legParts = new TripodPart[TripodGeometry.LEGS][];

    private double walked;
    private final Vec3[] footPrev = new Vec3[TripodGeometry.LEGS];
    private final Vec3[] footCurr = new Vec3[TripodGeometry.LEGS];

    public TripodEntity(EntityType<? extends TripodEntity> type, Level level) {
        super(type, level);
        this.stride = new StrideNavigation(level);
        this.noPhysics = true;
        setNoGravity(true);
        setPersistenceRequired();

        List<TripodPart> all = new ArrayList<>();
        hoodPart = new TripodPart(this, TripodDamage.Zone.HOOD, -1,
                (float) TripodGeometry.HOOD_WIDTH, (float) (TripodGeometry.HOOD_TOP - TripodGeometry.HOOD_BOTTOM));
        bodyPart = new TripodPart(this, TripodDamage.Zone.BODY, -1,
                (float) TripodGeometry.BODY_WIDTH, (float) (TripodGeometry.BODY_TOP - TripodGeometry.BODY_BOTTOM));
        all.add(hoodPart);
        all.add(bodyPart);
        for (int leg = 0; leg < TripodGeometry.LEGS; leg++) {
            List<TripodPart> legList = new ArrayList<>();
            for (int i = 0; i < THIGH_PARTS; i++) {
                legList.add(new TripodPart(this, TripodDamage.Zone.HIP, leg, THIGH_PART_SIZE, THIGH_PART_SIZE));
            }
            legList.add(new TripodPart(this, TripodDamage.Zone.KNEE, leg, KNEE_PART_SIZE, KNEE_PART_SIZE));
            for (int i = 0; i < SHIN_PARTS; i++) {
                legList.add(new TripodPart(this, TripodDamage.Zone.SHIN, leg, SHIN_PART_SIZE, SHIN_PART_SIZE));
            }
            legParts[leg] = legList.toArray(TripodPart[]::new);
            all.addAll(legList);
        }
        parts = all.toArray(TripodPart[]::new);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 600.0)
                .add(Attributes.ARMOR, 10.0)
                .add(Attributes.MOVEMENT_SPEED, 0.25)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.FOLLOW_RANGE, 64.0);
    }

    public StrideNavigation stride() {
        return stride;
    }

    /** Пройденный корпусом путь, блоков; для отладки застреваний. */
    public double walked() {
        return walked;
    }

    public double legSpeedFactor() {
        return legs.isReady() ? legs.speedFactor(position(), getYRot()) : 0.0;
    }

    public double legStretch() {
        return legs.isReady() ? legs.maxStretch(position(), getYRot()) : 0.0;
    }

    public TripodDamage damageState() {
        return damage;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        for (EntityDataAccessor<Vector3f> foot : DATA_FEET) {
            builder.define(foot, new Vector3f());
        }
        builder.define(DATA_LEGS_READY, false);
        builder.define(DATA_STEP_LEG, (byte) -1);
        builder.define(DATA_STEP_PROGRESS, 0.0f);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(5, new StrideWanderGoal(this));
    }

    @Override
    protected BodyRotationControl createBodyControl() {
        return new BodyRotationControl(this) {
            @Override
            public void clientTick() {
            }
        };
    }

    @Override
    public void tick() {
        super.tick();
        yBodyRot = getYRot();
        yHeadRot = yBodyRot;
        if (level().isClientSide) {
            tickClientFeet();
        }
    }

    @Override
    public void aiStep() {
        super.aiStep();
        updateParts();
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        Vec3 base = position();
        if (!legs.isReady()) {
            legs.reset(level(), base, getYRot());
        }

        Vec3 motion = steer(base);
        walked += motion.horizontalDistance();
        stride.tick(base);
        Vec3 moved = base.add(motion);
        legs.tick(level(), moved, getYRot(), motion);
        double y = legs.bodyBaseY(level(), moved, getYRot());
        setPos(moved.x, y, moved.z);
        syncLegs();
    }

    /** Поворот к точке пути и шаг вперёд с ограничением от ног. */
    private Vec3 steer(Vec3 base) {
        Vec3 waypoint = stride.nextWaypoint();
        if (waypoint == null) {
            return Vec3.ZERO;
        }
        double dx = waypoint.x - base.x;
        double dz = waypoint.z - base.z;
        double distance = Math.sqrt(dx * dx + dz * dz);
        float targetYaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0f;
        float yaw = Mth.wrapDegrees(Mth.approachDegrees(getYRot(), targetYaw, TURN_RATE));
        setYRot(yaw);
        yBodyRot = yaw;
        yHeadRot = yaw;

        double alignment = Math.cos(Mth.wrapDegrees(targetYaw - yaw) * Mth.DEG_TO_RAD);
        double speed = WotwConfig.STRIDE_SPEED.get() / TICKS_PER_SECOND * stride.speedModifier()
                * Math.max(0.0, alignment) * legs.speedFactor(base, yaw);
        return TripodGeometry.forward(yaw).scale(Math.min(speed, distance));
    }

    private void syncLegs() {
        for (int i = 0; i < TripodGeometry.LEGS; i++) {
            Vec3 foot = legs.foot(i);
            entityData.set(DATA_FEET.get(i), new Vector3f((float) foot.x, (float) foot.y, (float) foot.z));
        }
        entityData.set(DATA_LEGS_READY, true);
        entityData.set(DATA_STEP_LEG, (byte) legs.steppingLeg());
        entityData.set(DATA_STEP_PROGRESS, legs.stepProgress());
    }

    private void tickClientFeet() {
        for (int i = 0; i < TripodGeometry.LEGS; i++) {
            Vec3 current = syncedFoot(i);
            footPrev[i] = footCurr[i] != null ? footCurr[i] : current;
            footCurr[i] = current;
        }
    }

    private Vec3 syncedFoot(int leg) {
        if (!entityData.get(DATA_LEGS_READY)) {
            return TripodGeometry.restFoot(position(), leg, yBodyRot);
        }
        Vector3f v = entityData.get(DATA_FEET.get(leg));
        return new Vec3(v.x, v.y, v.z);
    }

    /** Точка опоры стопы на земле; на клиенте — с интерполяцией между тиками. */
    public Vec3 footPosition(int leg, float partialTick) {
        if (!level().isClientSide) {
            return legs.isReady() ? legs.foot(leg) : TripodGeometry.restFoot(position(), leg, getYRot());
        }
        if (footCurr[leg] == null) {
            return syncedFoot(leg);
        }
        return footPrev[leg].lerp(footCurr[leg], partialTick);
    }

    public int steppingLeg() {
        return entityData.get(DATA_STEP_LEG);
    }

    public float stepProgress() {
        return entityData.get(DATA_STEP_PROGRESS);
    }

    private void updateParts() {
        Vec3 base = position();
        float yaw = yBodyRot;
        hoodPart.moveCenterTo(base.add(0.0, (TripodGeometry.HOOD_BOTTOM + TripodGeometry.HOOD_TOP) * 0.5, 0.0));
        bodyPart.moveCenterTo(base.add(0.0, (TripodGeometry.BODY_BOTTOM + TripodGeometry.BODY_TOP) * 0.5, 0.0));

        Vector3d knee = new Vector3d();
        for (int leg = 0; leg < TripodGeometry.LEGS; leg++) {
            Vec3 hip = TripodGeometry.hip(base, leg, yaw);
            Vec3 ankle = footPosition(leg, 1.0f).add(0.0, TripodGeometry.ANKLE, 0.0);
            Vec3 out = TripodGeometry.legDirection(leg, yaw);
            LegSolver.knee(new Vector3d(hip.x, hip.y, hip.z), new Vector3d(ankle.x, ankle.y, ankle.z),
                    TripodGeometry.THIGH, TripodGeometry.SHIN, new Vector3d(out.x, 0.0, out.z), knee);
            Vec3 kneePos = new Vec3(knee.x, knee.y, knee.z);

            TripodPart[] list = legParts[leg];
            for (int i = 0; i < THIGH_PARTS; i++) {
                list[i].moveCenterTo(hip.lerp(kneePos, (i + 0.5) / THIGH_PARTS));
            }
            list[THIGH_PARTS].moveCenterTo(kneePos);
            for (int i = 0; i < SHIN_PARTS; i++) {
                list[THIGH_PARTS + 1 + i].moveCenterTo(kneePos.lerp(ankle, (i + 0.5) / SHIN_PARTS));
            }
        }
    }

    boolean hurtPart(TripodPart part, DamageSource source, float amount) {
        float scaled = amount * part.zone().multiplier();
        if (!part.zone().isLeg()) {
            return hurt(source, scaled);
        }
        if (level().isClientSide || isInvulnerableTo(source)) {
            return false;
        }
        damage.damageLeg(part.leg(), scaled);
        playHurtSound(source);
        return true;
    }

    @Override
    public boolean isMultipartEntity() {
        return true;
    }

    @Override
    public PartEntity<?>[] getParts() {
        return parts;
    }

    @Override
    public void setId(int id) {
        super.setId(id);
        for (int i = 0; i < parts.length; i++) {
            parts[i].setId(id + i + 1);
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        damage.save(tag);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        damage.load(tag);
    }

    /** Позиция приходит каждый тик, сглаживает её интерполяция рендера. */
    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        super.lerpTo(x, y, z, yRot, xRot, 1);
    }

    @Override
    public void travel(Vec3 travelVector) {
    }

    @Override
    protected void pushEntities() {
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isInWall() {
        return false;
    }

    @Override
    protected int decreaseAirSupply(int currentAir) {
        return currentAir;
    }

    @Override
    public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public boolean shouldDespawnInPeaceful() {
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
