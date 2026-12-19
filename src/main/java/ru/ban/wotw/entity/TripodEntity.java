package ru.ban.wotw.entity;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.joml.Vector3d;
import org.joml.Vector3f;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import ru.ban.wotw.item.RepairPartItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.item.Item;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.ai.control.LookControl;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.PartEntity;
import ru.ban.wotw.config.WotwConfig;
import ru.ban.wotw.entity.ai.StrideNavigation;
import ru.ban.wotw.entity.ai.StrideWanderGoal;
import ru.ban.wotw.entity.ai.TripodAttackGoal;
import ru.ban.wotw.entity.ai.TripodTargetGoal;
import ru.ban.wotw.entity.tripod.LegSolver;
import ru.ban.wotw.entity.tripod.TripodDamage;
import ru.ban.wotw.entity.tripod.TripodFall;
import ru.ban.wotw.entity.tripod.TripodLamps;
import ru.ban.wotw.entity.tripod.TripodGeometry;
import ru.ban.wotw.entity.tripod.TripodLegs;
import ru.ban.wotw.entity.tripod.TripodTerrain;
import ru.ban.wotw.WotwEntities;
import ru.ban.wotw.WotwItems;
import ru.ban.wotw.weapon.ArmTentacle;
import ru.ban.wotw.weapon.Ballistics;
import ru.ban.wotw.WotwSounds;
import ru.ban.wotw.weapon.HeatRay;
import ru.ban.wotw.weapon.ProbeCamera;
import ru.ban.wotw.weapon.TentacleTip;
import ru.ban.wotw.world.RedWeed;
import ru.ban.wotw.weapon.TentacleGrab;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Боевая машина марсиан. Сервер ведёт походку и навигацию, клиент по
 * синхронизированным стопам решает IK ног. Основной bbox маленький и
 * не коллизионный: попадания принимают части {@link TripodPart}.
 */
public class TripodEntity extends PathfinderMob implements GeoEntity, HeatRay.Owner {
    public static final float WIDTH = 2.0f;
    public static final float HEIGHT = 4.0f;
    /** Глаза — в колпаке: видимость и прицел считаются оттуда, а не от земли. */
    public static final float EYE_HEIGHT = (float) TripodGeometry.EYE_HEIGHT;

    private static final double RENDER_HEIGHT = 33.0;
    private static final double RENDER_RADIUS = 20.0;
    /** Растяжение ноги, которого шагом не достичь (в работе не больше ~1). */
    private static final double TELEPORT_STRETCH = 2.0;
    private static final double RENDER_DISTANCE_BLOCKS = 256.0;
    private static final float TURN_RATE = 2.5f;
    private static final int ULLA_COOLDOWN = 200;
    /** Позванные отвечают своим «улла» не сразу, вразнобой. */
    private static final int ULLA_ANSWER_MIN = 20;
    private static final int ULLA_ANSWER_SPREAD = 40;
    private static final int AMBIENT_INTERVAL = 240;
    /** Хромая машина опускает колпак примерно до 15 блоков. */
    private static final double LIMP_CROUCH = TripodGeometry.EYE_HEIGHT - 15.0;
    private static final double LIMP_SPEED = 0.55;
    private static final int RED_WEED_INTERVAL = 100;
    private static final int RETURN_IDLE_TICKS = 200;
    private static final long TICKS_PER_DAY = 24000L;
    /** «Время не задано»: отрицательное время законно — отладка старит назад от начала мира. */
    private static final long UNSET = Long.MIN_VALUE;
    /** Полдня болезни перед гибелью экипажа. */
    private static final long SICK_TICKS = 12000L;
    /** Метка тех, кем уже кормились марсиане: машины их больше не ловят. */
    public static final String FED_TAG = "wotw_fed";
    /** Наклон лежащей ноги к земле, если бедро у самой земли (как LEG_DIP модели). */
    private static final double LAID_LEG_DIP = 0.07;
    private static final double FEED_DISTANCE = 14.0;
    private static final int FEED_EFFECT_TICKS = 400;
    private static final int RED_WEED_ATTEMPTS = 8;
    /** Чем придавливает рухнувший колпак и где: полоса вдоль направления падения. */
    private static final float CRUSH_DAMAGE = 40.0f;
    private static final double STOMP_RADIUS = 2.5;
    private static final double STOMP_CRUSH_RADIUS = 1.3;
    private static final float STOMP_DAMAGE = 16.0f;
    private static final double STOMP_PUSH = 0.7;
    private static final double CRUSH_FROM = 12.0;
    private static final double CRUSH_TO = 32.0;
    private static final double CRUSH_HALF_WIDTH = 4.0;
    private static final String TAG_DOWNED = "Downed";
    private static final String TAG_OWNER = "Owner";
    private static final String TAG_RAY_BROKEN = "RayBroken";
    /** Корпус нужно починить хотя бы до этой доли, чтобы машина встала. */
    public static final float RISE_HEALTH_FRACTION = 0.5f;
    private static final float PLATE_REPAIR = 150.0f;
    private static final double PILOT_EXIT_DISTANCE = 4.0;
    private static final int SALVAGE_TOTAL = 12;
    private static final int SALVAGE_COOLDOWN = 20;
    private static final int SALVAGE_TOOL_WEAR = 3;
    private static final float SALVAGE_PART_CHANCE = 0.2f;
    public static final String KEY_SALVAGE = "message.wotw.salvage";
    private static final double PILOT_EYE_RAISE = 0.2;
    /** Ночью вплотную машина замечает и без света. */
    private static final double CLOSE_SIGHT = 8.0;
    /** Сколько машина помнит цель, ушедшую из луча. */
    private static final int MEMORY_TICKS = 100;
    private static final String TAG_FALL_DIR = "FallDir";
    public static final String KEY_STATUS = "message.wotw.repair.status";
    public static final String KEY_RISING = "message.wotw.repair.rising";
    public static final String KEY_NOT_NEEDED = "message.wotw.repair.not_needed";
    public static final String KEY_RAY_BROKEN = "message.wotw.repair.ray_broken";
    public static final String KEY_RAY_OK = "message.wotw.repair.ray_ok";
    private static final String TAG_FALL_PIVOT = "FallPivot";
    private static final float HOOD_TURN_RATE = 4.0f;
    private static final float HOOD_MAX_YAW = 120.0f;
    private static final float HOOD_AIM_TOLERANCE = 10.0f;
    private static final int CHARGE_PARTICLES = 3;
    private static final int IMPACT_FLAMES = 3;
    private static final float IMPACT_SPARK_CHANCE = 0.4f;
    private static final float IMPACT_COLUMN_CHANCE = 0.3f;
    private static final DustParticleOptions CHARGE_DUST =
            new DustParticleOptions(new Vector3f(0.35f, 1.0f, 0.45f), 1.6f);
    private static final double TICKS_PER_SECOND = 20.0;

    private static final int THIGH_PARTS = 3;
    private static final int SHIN_PARTS = 4;
    private static final float THIGH_PART_SIZE = 1.6f;
    private static final float KNEE_PART_SIZE = 2.2f;
    private static final float SHIN_PART_SIZE = 1.4f;
    private static final float TENTACLE_PART_SIZE = 1.6f;
    /** Хитбокс щупальца ставится ближе к кончику: по нему и бьют, спасая жертву. */
    private static final double TENTACLE_PART_AT = 0.75;

    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.tripod.idle");

    private static final List<EntityDataAccessor<Vector3f>> DATA_FEET = List.of(
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.VECTOR3),
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.VECTOR3),
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.VECTOR3));
    private static final EntityDataAccessor<Boolean> DATA_LEGS_READY =
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Byte> DATA_STEP_LEG =
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> DATA_BEAM_STATE =
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Vector3f> DATA_BEAM_END =
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Byte> DATA_GRAB_PHASE =
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> DATA_GRAB_TENTACLE =
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Vector3f> DATA_GRAB_TIP =
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Integer> DATA_GRAB_VICTIM =
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_GRAB_PROGRESS =
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Vector3f> DATA_LIFT_START =
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.VECTOR3);
    /** Камера на щупальце: состояние, позиция, взгляд (yaw, pitch) и фонарь (z = 1). */
    private static final EntityDataAccessor<Byte> DATA_PROBE_STATE =
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Vector3f> DATA_PROBE_POS =
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Vector3f> DATA_PROBE_LOOK =
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.VECTOR3);
    /** Ручное щупальце: состояние, позиция, взгляд (yaw, pitch, доля выламывания), id пойманного. */
    private static final EntityDataAccessor<Byte> DATA_ARM_STATE =
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Vector3f> DATA_ARM_POS =
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Vector3f> DATA_ARM_LOOK =
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Integer> DATA_ARM_HELD =
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT);
    /** Доля падения сбитой машины: 0 — стоит, 1 — лежит. */
    private static final EntityDataAccessor<Float> DATA_FALL =
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.FLOAT);
    /** Куда падает машина: горизонтальное направление (x, z); y — высота оси над основанием (уровень земли). */
    private static final EntityDataAccessor<Vector3f> DATA_FALL_DIR =
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Boolean> DATA_RAY_BROKEN =
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.BOOLEAN);
    /** Машина мертва от земных микробов: стоит неподвижно, фонари погасли. */
    private static final EntityDataAccessor<Boolean> DATA_LIFELESS =
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.BOOLEAN);
    /** id сущности пилота или -1: клиенту нужно знать, кто за управлением (камера, HUD). */
    private static final EntityDataAccessor<Integer> DATA_PILOT =
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_SMOKE_COOLDOWN =
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.INT);
    /** Доля прочности каждой ноги для HUD игрока. */
    private static final List<EntityDataAccessor<Float>> DATA_LEG_HEALTH = List.of(
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.FLOAT),
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.FLOAT),
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.FLOAT));
    private static final EntityDataAccessor<Float> DATA_STEP_PROGRESS =
            SynchedEntityData.defineId(TripodEntity.class, EntityDataSerializers.FLOAT);

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private final TripodLegs legs = new TripodLegs();
    private final TripodDamage damage = new TripodDamage();
    private final StrideNavigation stride;
    private final HeatRay heatRay = new HeatRay(this);
    private final TripodPart[] parts;
    private final TripodPart hoodPart;
    private final TripodPart bodyPart;
    private final TripodPart[][] legParts = new TripodPart[TripodGeometry.LEGS][];
    private final TripodPart tentaclePart;
    private final TentacleGrab grab = new TentacleGrab(this);
    private final ProbeCamera probe = new ProbeCamera(this);
    private Vec3 probePrev;
    private Vec3 probeCurr;
    private final ArmTentacle arm = new ArmTentacle(this);
    private Vec3 armPrev;
    private Vec3 armCurr;

    private double walked;
    private int nextUllaTick;
    private int ullaAnswerTick = -1;
    private boolean downed;
    private final TripodPilot pilotInput = new TripodPilot(this);
    private boolean rising;
    private int salvaged;
    private UUID owner;
    private int targetSeenTick;
    /** Яма своего цилиндра: туда машина несёт пленников. */
    private Vec3 home;
    private UUID homeCylinder;
    private int idleWithPrisoners;
    /** Игровое время высадки: от него считаются дни до гибели экипажа от микробов. */
    private long landedAt = UNSET;
    private int fallTicks;
    private boolean smokeFromLeft;
    private final Vec3[] footPrev = new Vec3[TripodGeometry.LEGS];
    private final Vec3[] footCurr = new Vec3[TripodGeometry.LEGS];
    /** Сглаженная доля скорости от ног: корпус разгоняется и тормозит плавно. */
    private double gaitFactor;
    /** Скорость, с которой корпус хочет идти (без торможения ногами): по ней стопы выносятся вперёд. */
    private Vec3 gaitIntent = Vec3.ZERO;
    private static final double GAIT_ACCEL = 0.06;
    private static final double GAIT_BRAKE = 0.3;
    private float stepProgressPrev;
    private float stepProgressCurr;
    private int stepLegCurr = -1;

    public TripodEntity(EntityType<? extends TripodEntity> type, Level level) {
        super(type, level);
        this.stride = new StrideNavigation(level);
        this.noPhysics = true;
        // Колпак поворачивает только turnHood; штатный LookControl тянул бы его к корпусу
        this.lookControl = new LookControl(this) {
            @Override
            public void tick() {
            }
        };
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
        tentaclePart = new TripodPart(this, TripodDamage.Zone.TENTACLE, -1, TENTACLE_PART_SIZE, TENTACLE_PART_SIZE);
        all.add(tentaclePart);
        parts = all.toArray(TripodPart[]::new);
    }

    @Override
    protected float getStandingEyeHeight(Pose pose, EntityDimensions dimensions) {
        return EYE_HEIGHT;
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
    protected void defineSynchedData() {
        super.defineSynchedData();
        for (EntityDataAccessor<Vector3f> foot : DATA_FEET) {
            entityData.define(foot, new Vector3f());
        }
        entityData.define(DATA_LEGS_READY, false);
        entityData.define(DATA_STEP_LEG, (byte) -1);
        entityData.define(DATA_STEP_PROGRESS, 0.0f);
        entityData.define(DATA_FALL, 0.0f);
        entityData.define(DATA_RAY_BROKEN, false);
        entityData.define(DATA_PILOT, -1);
        entityData.define(DATA_LIFELESS, false);
        entityData.define(DATA_SMOKE_COOLDOWN, 0);
        entityData.define(DATA_FALL_DIR, new Vector3f(0.0f, 0.0f, 1.0f));
        for (EntityDataAccessor<Float> leg : DATA_LEG_HEALTH) {
            entityData.define(leg, 1.0f);
        }
        entityData.define(DATA_BEAM_STATE, (byte) HeatRay.State.IDLE.ordinal());
        entityData.define(DATA_BEAM_END, new Vector3f());
        entityData.define(DATA_GRAB_PHASE, (byte) TentacleGrab.Phase.IDLE.ordinal());
        entityData.define(DATA_GRAB_TENTACLE, (byte) 0);
        entityData.define(DATA_GRAB_TIP, new Vector3f());
        entityData.define(DATA_GRAB_VICTIM, -1);
        entityData.define(DATA_GRAB_PROGRESS, 0.0f);
        entityData.define(DATA_LIFT_START, new Vector3f());
        entityData.define(DATA_PROBE_STATE, (byte) TentacleTip.State.STOWED.ordinal());
        entityData.define(DATA_PROBE_POS, new Vector3f());
        entityData.define(DATA_PROBE_LOOK, new Vector3f());
        entityData.define(DATA_ARM_STATE, (byte) TentacleTip.State.STOWED.ordinal());
        entityData.define(DATA_ARM_POS, new Vector3f());
        entityData.define(DATA_ARM_LOOK, new Vector3f());
        entityData.define(DATA_ARM_HELD, -1);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(2, new TripodAttackGoal(this));
        goalSelector.addGoal(5, new StrideWanderGoal(this));
        // Ответ на удар: в том числе захваченной игроком машине, напавшей первой
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new TripodTargetGoal<>(this, Player.class));
        targetSelector.addGoal(3, new TripodTargetGoal<>(this, IronGolem.class));
        targetSelector.addGoal(4, new TripodTargetGoal<>(this, AbstractVillager.class));
        // Охотится на всё живое: монстры и животные (марсиане — PathfinderMob, сюда не входят)
        targetSelector.addGoal(5, new TripodTargetGoal<>(this, Monster.class));
        targetSelector.addGoal(6, new TripodTargetGoal<>(this, Animal.class));
    }

    /** Новая цель — сигнал «улла»: триножники рядом без цели берут её же. */
    @Override
    public void setTarget(LivingEntity target) {
        LivingEntity previous = getTarget();
        super.setTarget(target);
        if (target != previous) {
            targetSeenTick = tickCount;
        }
        if (target != null && target != previous && !level().isClientSide && tickCount >= nextUllaTick) {
            nextUllaTick = tickCount + ULLA_COOLDOWN;
            ulla();
            callOthers(target);
        }
    }

    /** «Улла» по команде пилота. */
    public void hoot() {
        ulla();
    }

    /** Сигнал «улла»: пока без звука — звуки «уллы» будут заменены (события TRIPOD_ULLA/DEATH оставлены). */
    private void ulla() {
    }

    private void callOthers(LivingEntity target) {
        double radius = WotwConfig.ULLA_CALL_RADIUS.get();
        for (TripodEntity other : level().getEntitiesOfClass(TripodEntity.class, getBoundingBox().inflate(radius),
                t -> t != this && t.isAlive() && t.getTarget() == null)) {
            other.nextUllaTick = other.tickCount + ULLA_COOLDOWN;
            other.ullaAnswerTick = other.tickCount + ULLA_ANSWER_MIN + random.nextInt(ULLA_ANSWER_SPREAD);
            other.setTarget(target);
        }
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
        if (level().isClientSide) {
            tickClientFeet();
            tickClientBeam();
            probePrev = probeCurr == null ? probePosition() : probeCurr;
            probeCurr = probePosition();
            armPrev = armCurr == null ? armPosition() : armCurr;
            armCurr = armPosition();
        }
    }

    @Override
    public void aiStep() {
        super.aiStep();
        // Падение и подъём идут и у машины без ИИ (NoAI), поэтому здесь, а не в шаге ИИ
        if (!level().isClientSide && downed) {
            tickFall();
        }
        if (!level().isClientSide && isNoAi() && !downed) {
            standStill();
        }
        if (!level().isClientSide) {
            tickMicrobes();
        }
        if (!level().isClientSide) {
            // Прочность ног нужна HUD и у сбитой машины, у которой шаг ИИ не идёт
            for (int i = 0; i < TripodGeometry.LEGS; i++) {
                entityData.set(DATA_LEG_HEALTH.get(i), damage.legHealth(i) / TripodDamage.LEG_MAX_HEALTH);
            }
        }
        updateParts();
    }

    /**
     * Машину перенесли (/tp, перенос командой) дальше, чем достаёт нога:
     * стопы остались на старом месте, ноги растянуты и ход стоит — их надо поставить заново.
     */
    private boolean wasTeleported() {
        return legs.isReady() && legs.maxStretch(position(), getYRot()) > TELEPORT_STRETCH;
    }

    /** Без ИИ (NoAI) машина не ходит и не стреляет, но стоит на земле: ноги и корпус по рельефу. */
    private void standStill() {
        Vec3 base = position();
        if (!legs.isReady() || wasTeleported()) {
            legs.reset(level(), base, getYRot());
        }
        legs.tick(level(), base, getYRot(), Vec3.ZERO);
        double y = legs.bodyBaseY(level(), base, getYRot(), isLimping() ? LIMP_CROUCH : 0.0);
        setPos(base.x, y, base.z);
        syncLegs();
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (downed || isLifeless() || pilot() == null && !probe.isDebugHeld()) {
            probe.stow((ServerLevel) level());
        }
        if (downed || isLifeless() || pilot() == null) {
            arm.stow((ServerLevel) level());
        }
        syncProbe();
        syncArm();
        if (downed || isLifeless()) {
            return;
        }
        if (tickCount == ullaAnswerTick) {
            ulla();
        }
        // Цель, переданная сигналом «улла», не ведётся целевой задачей — сбрасываем сами
        LivingEntity target = getTarget();
        if (target != null && (!target.isAlive() || target.isRemoved() || target.getVehicle() instanceof TripodEntity)) {
            setTarget(null);
        }
        trackTargetAtNight();
        returnPrisoners((ServerLevel) level());
        if (tickCount % RED_WEED_INTERVAL == 0) {
            RedWeed.seed((ServerLevel) level(), blockPosition(), WotwConfig.RED_WEED_RADIUS.get(), RED_WEED_ATTEMPTS,
                    random);
        }
        Vec3 base = position();
        if (!legs.isReady() || wasTeleported()) {
            legs.reset(level(), base, getYRot());
        }

        Player pilot = pilot();
        // Своя машина без пилота стоит; чужая идёт по навигации
        gaitIntent = Vec3.ZERO;
        Vec3 motion = pilot != null ? pilotInput.steer(base, pilot) : owner != null ? Vec3.ZERO : steer(base);
        walked += motion.horizontalDistance();
        stride.tick(base);
        Vec3 moved = base.add(motion);
        int stepping = legs.steppingLeg();
        legs.tick(level(), moved, getYRot(), motion.horizontalDistanceSqr() > gaitIntent.horizontalDistanceSqr()
                ? motion : gaitIntent);
        if (stepping >= 0 && legs.steppingLeg() != stepping) {
            stomp((ServerLevel) level(), stepping);
        }
        double crouch = Math.max(grab.isReaching() ? TripodGeometry.CROUCH_DEPTH : 0.0, isLimping() ? LIMP_CROUCH : 0.0);
        double y = legs.bodyBaseY(level(), moved, getYRot(), crouch);
        setPos(moved.x, y, moved.z);
        if (pilot != null) {
            pilotInput.tick((ServerLevel) level(), pilot);
            syncProbe();
        }
        int smokeCooldown = entityData.get(DATA_SMOKE_COOLDOWN);
        if (smokeCooldown > 0) {
            entityData.set(DATA_SMOKE_COOLDOWN, smokeCooldown - 1);
        }
        boolean aimed = turnHood(pilot != null ? pilotInput.aimPoint() : heatRay.aim());
        if (isRayBroken()) {
            heatRay.stop();
        } else {
            heatRay.tick((ServerLevel) level(), aimed);
        }
        grab.tick((ServerLevel) level());
        syncGrab();
        syncLegs();
        entityData.set(DATA_BEAM_STATE, (byte) heatRay.state().ordinal());
        // На зарядке клиенту нужна точка прицела, чтобы заранее навести генератор
        Vec3 aim = heatRay.aim();
        Vec3 end = heatRay.state() == HeatRay.State.CHARGING && aim != null ? aim : heatRay.beamEnd();
        entityData.set(DATA_BEAM_END, new Vector3f((float) end.x, (float) end.y, (float) end.z));
    }

    /**
     * Поворачивает колпак к точке прицела в пределах ±120° от корпуса.
     * @return колпак смотрит на цель и можно стрелять
     */
    private boolean turnHood(Vec3 aim) {
        float desired = yBodyRot;
        if (aim != null) {
            Vec3 from = position();
            desired = (float) (Mth.atan2(aim.z - from.z, aim.x - from.x) * Mth.RAD_TO_DEG) - 90.0f;
        }
        float relative = Mth.clamp(Mth.wrapDegrees(desired - yBodyRot), -HOOD_MAX_YAW, HOOD_MAX_YAW);
        yHeadRot = Mth.approachDegrees(yHeadRot, yBodyRot + relative, HOOD_TURN_RATE);
        return aim != null && Math.abs(Mth.wrapDegrees(desired - yHeadRot)) < HOOD_AIM_TOLERANCE;
    }

    /**
     * Пускает канистру чёрного дыма из трубы (поочерёдно левой и правой)
     * по баллистической дуге к точке.
     */
    public void launchSmoke(Vec3 target) {
        Vec3 px = smokeFromLeft ? TripodGeometry.SMOKE_MUZZLE_L_PX : TripodGeometry.SMOKE_MUZZLE_R_PX;
        smokeFromLeft = !smokeFromLeft;
        Vec3 from = TripodGeometry.modelPoint(position(), px, yBodyRot);
        SmokeCanisterEntity canister = new SmokeCanisterEntity(WotwEntities.SMOKE_CANISTER.get(), this, from, level());
        canister.setDeltaMovement(Ballistics.launchVelocity(from, target, SmokeCanisterEntity.GRAVITY));
        level().addFreshEntity(canister);
        playSound(SoundEvents.DISPENSER_LAUNCH, 3.0f, 0.5f);
    }

    public HeatRay heatRay() {
        return heatRay;
    }

    @Override
    public Entity shooter() {
        return this;
    }

    /** Генератор наведён на прицел: линза лежит на линии ось — цель. */
    @Override
    public Vec3 muzzle() {
        return aimedMuzzle(position(), yHeadRot, heatRay.aim());
    }

    public Vec3 heatRayPivot(Vec3 base, float headYaw) {
        return TripodGeometry.modelPoint(base, TripodGeometry.HEAT_RAY_PIVOT_PX, headYaw);
    }

    private Vec3 aimedMuzzle(Vec3 base, float headYaw, Vec3 aim) {
        if (aim == null) {
            return TripodGeometry.modelPoint(base, TripodGeometry.MUZZLE_PX, headYaw);
        }
        Vec3 pivot = heatRayPivot(base, headYaw);
        return pivot.add(aim.subtract(pivot).normalize().scale(TripodGeometry.HEAT_RAY_REACH));
    }

    /** Дуло с интерполяцией для рендера; на зарядке и выстреле — наведённое на прицел. */
    public Vec3 muzzle(float partialTick) {
        float headYaw = Mth.rotLerp(partialTick, yHeadRotO, yHeadRot);
        return aimedMuzzle(getPosition(partialTick), headYaw,
                beamState() == HeatRay.State.IDLE ? null : beamEnd());
    }

    public HeatRay.State beamState() {
        return HeatRay.State.values()[entityData.get(DATA_BEAM_STATE)];
    }

    public Vec3 beamEnd() {
        Vector3f v = entityData.get(DATA_BEAM_END);
        return new Vec3(v.x, v.y, v.z);
    }

    private void tickClientBeam() {
        HeatRay.State state = beamState();
        if (state == HeatRay.State.CHARGING) {
            Vec3 m = muzzle();
            for (int i = 0; i < CHARGE_PARTICLES; i++) {
                level().addParticle(CHARGE_DUST, m.x + random.nextGaussian() * 0.4, m.y + random.nextGaussian() * 0.4,
                        m.z + random.nextGaussian() * 0.4, 0.0, 0.0, 0.0);
            }
        } else if (state == HeatRay.State.FIRING) {
            impactParticles(beamEnd());
            level().addParticle(CHARGE_DUST, muzzle().x, muzzle().y, muzzle().z, 0.0, 0.0, 0.0);
        }
    }

    /** Точка попадания луча: языки огня, брызги искр и столб дыма. */
    private void impactParticles(Vec3 end) {
        for (int i = 0; i < IMPACT_FLAMES; i++) {
            level().addParticle(ParticleTypes.FLAME, end.x + random.nextGaussian() * 0.3, end.y,
                    end.z + random.nextGaussian() * 0.3,
                    random.nextGaussian() * 0.06, 0.06 + random.nextDouble() * 0.1, random.nextGaussian() * 0.06);
        }
        if (random.nextFloat() < IMPACT_SPARK_CHANCE) {
            level().addParticle(ParticleTypes.LAVA, end.x, end.y, end.z, 0.0, 0.0, 0.0);
        }
        level().addParticle(ParticleTypes.LARGE_SMOKE, end.x, end.y + 0.3, end.z,
                random.nextGaussian() * 0.02, 0.08, random.nextGaussian() * 0.02);
        if (random.nextFloat() < IMPACT_COLUMN_CHANCE) {
            level().addAlwaysVisibleParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, end.x, end.y + 0.5, end.z,
                    0.0, 0.07, 0.0);
        }
    }

    /** Поворот к точке пути и шаг вперёд с ограничением от ног. */
    private Vec3 steer(Vec3 base) {
        Vec3 waypoint = stride.nextWaypoint();
        if (waypoint == null) {
            turnBodyTowardAim(base);
            return Vec3.ZERO;
        }
        double dx = waypoint.x - base.x;
        double dz = waypoint.z - base.z;
        double distance = Math.sqrt(dx * dx + dz * dz);
        float targetYaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0f;
        float yaw = Mth.wrapDegrees(Mth.approachDegrees(getYRot(), targetYaw, TURN_RATE));
        float hoodRelative = Mth.wrapDegrees(yHeadRot - yBodyRot);
        setYRot(yaw);
        yBodyRot = yaw;
        yHeadRot = yaw + hoodRelative;

        double alignment = Math.cos(Mth.wrapDegrees(targetYaw - yaw) * Mth.DEG_TO_RAD);
        double intent = WotwConfig.STRIDE_SPEED.get() / TICKS_PER_SECOND * stride.speedModifier() * (1.0 - 0.8 * sickness())
                * Math.max(0.0, alignment) * (isLimping() ? LIMP_SPEED : 1.0);
        gaitIntent = TripodGeometry.forward(yaw).scale(Math.min(intent, distance));
        return TripodGeometry.forward(yaw).scale(Math.min(intent * gaitFactor(base, yaw), distance));
    }

    /**
     * Ход под пилотом: корпус доворачивает к targetYaw и идёт вперёд (throttle > 0)
     * или назад, со всеми ограничениями ног и хромоты.
     */
    Vec3 drive(Vec3 base, float targetYaw, double throttle) {
        float hoodRelative = Mth.wrapDegrees(yHeadRot - yBodyRot);
        float yaw = Mth.wrapDegrees(Mth.approachDegrees(getYRot(), targetYaw, TURN_RATE));
        setYRot(yaw);
        yBodyRot = yaw;
        yHeadRot = yaw + hoodRelative;
        double alignment = throttle > 0 ? Math.max(0.0, Math.cos(Mth.wrapDegrees(targetYaw - yaw) * Mth.DEG_TO_RAD))
                : 1.0;
        double intent = WotwConfig.STRIDE_SPEED.get() / TICKS_PER_SECOND * alignment * (isLimping() ? LIMP_SPEED : 1.0)
                * throttle;
        gaitIntent = TripodGeometry.forward(yaw).scale(intent);
        return gaitIntent.scale(gaitFactor(base, yaw));
    }

    /** Разгон медленный, торможение быстрое: ноги не перетягиваются, а корпус не дёргается. */
    private double gaitFactor(Vec3 base, float yaw) {
        double raw = legs.speedFactor(base, yaw);
        gaitFactor = raw < gaitFactor ? Math.max(raw, gaitFactor - GAIT_BRAKE) : Math.min(raw, gaitFactor + GAIT_ACCEL);
        return gaitFactor;
    }

    /** Стоя на месте, разворачивает корпус, если цель вне поворота колпака. */
    private void turnBodyTowardAim(Vec3 base) {
        Vec3 aim = heatRay.aim();
        if (aim == null) {
            return;
        }
        float desired = (float) (Mth.atan2(aim.z - base.z, aim.x - base.x) * Mth.RAD_TO_DEG) - 90.0f;
        if (Math.abs(Mth.wrapDegrees(desired - getYRot())) < HOOD_MAX_YAW - HOOD_AIM_TOLERANCE) {
            return;
        }
        float hoodRelative = Mth.wrapDegrees(yHeadRot - yBodyRot);
        float yaw = Mth.wrapDegrees(Mth.approachDegrees(getYRot(), desired, TURN_RATE));
        setYRot(yaw);
        yBodyRot = yaw;
        yHeadRot = yaw + hoodRelative;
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
        int leg = entityData.get(DATA_STEP_LEG);
        float progress = entityData.get(DATA_STEP_PROGRESS);
        stepProgressPrev = leg == stepLegCurr ? stepProgressCurr : 0.0f;
        stepProgressCurr = progress;
        stepLegCurr = leg;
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

    /** Прочность ноги от 0 до 1 (синхронизирована для HUD). */
    public float legHealthRatio(int leg) {
        return entityData.get(DATA_LEG_HEALTH.get(leg));
    }

    public int steppingLeg() {
        return entityData.get(DATA_STEP_LEG);
    }

    public float stepProgress() {
        return entityData.get(DATA_STEP_PROGRESS);
    }

    /** Фаза шага, сглаженная между тиками (клиент): качка корпуса без ступенек 20 Гц. */
    public float stepProgress(float partialTick) {
        if (!level().isClientSide || stepLegCurr != steppingLeg()) {
            return stepProgress();
        }
        return Mth.lerp(partialTick, stepProgressPrev, stepProgressCurr);
    }

    private void syncGrab() {
        entityData.set(DATA_GRAB_PHASE, (byte) grab.phase().ordinal());
        entityData.set(DATA_GRAB_TENTACLE, (byte) grab.tentacle());
        entityData.set(DATA_GRAB_TIP, toVector(grab.tip()));
        entityData.set(DATA_GRAB_VICTIM, grab.victim() == null ? -1 : grab.victim().getId());
        entityData.set(DATA_GRAB_PROGRESS, grab.progress());
        entityData.set(DATA_LIFT_START, toVector(grab.liftStart()));
    }

    private void syncProbe() {
        entityData.set(DATA_PROBE_STATE, (byte) probe.state().ordinal());
        entityData.set(DATA_PROBE_POS, toVector(probe.position()));
        entityData.set(DATA_PROBE_LOOK, new Vector3f(probe.yaw(), probe.pitch(), probe.lamp() ? 1.0f : 0.0f));
    }

    private void syncArm() {
        entityData.set(DATA_ARM_STATE, (byte) arm.state().ordinal());
        entityData.set(DATA_ARM_POS, toVector(arm.position()));
        entityData.set(DATA_ARM_LOOK, new Vector3f(arm.yaw(), arm.pitch(), arm.breakProgress()));
        entityData.set(DATA_ARM_HELD, arm.held() == null ? -1 : arm.held().getId());
    }

    public ArmTentacle arm() {
        return arm;
    }

    public TentacleTip.State armState() {
        return TentacleTip.State.values()[entityData.get(DATA_ARM_STATE)];
    }

    public Vec3 armPosition() {
        return toVec(entityData.get(DATA_ARM_POS));
    }

    /** Кончик ручного щупальца между тиками (клиент). */
    public Vec3 armPosition(float partialTick) {
        if (armPrev == null || armCurr == null) {
            return armPosition();
        }
        return armPrev.lerp(armCurr, partialTick);
    }

    public float armYaw() {
        return entityData.get(DATA_ARM_LOOK).x;
    }

    public float armPitch() {
        return entityData.get(DATA_ARM_LOOK).y;
    }

    public float armBreakProgress() {
        return entityData.get(DATA_ARM_LOOK).z;
    }

    /** id существа, которое висит на ручном щупальце, или -1. */
    public int armHeldId() {
        return entityData.get(DATA_ARM_HELD);
    }

    public ProbeCamera probe() {
        return probe;
    }

    public TentacleTip.State probeState() {
        return TentacleTip.State.values()[entityData.get(DATA_PROBE_STATE)];
    }

    public Vec3 probePosition() {
        return toVec(entityData.get(DATA_PROBE_POS));
    }

    /** Камера между тиками (клиент): сглаженная позиция для рендера и вида. */
    public Vec3 probePosition(float partialTick) {
        if (probePrev == null || probeCurr == null) {
            return probePosition();
        }
        return probePrev.lerp(probeCurr, partialTick);
    }

    public float probeYaw() {
        return entityData.get(DATA_PROBE_LOOK).x;
    }

    public float probePitch() {
        return entityData.get(DATA_PROBE_LOOK).y;
    }

    public boolean probeLamp() {
        return entityData.get(DATA_PROBE_LOOK).z > 0.5f;
    }

    /** Блоки света фонаря камеры не должны пережить машину. */
    @Override
    public void remove(RemovalReason reason) {
        if (level() instanceof ServerLevel server) {
            probe.clearLights(server);
        }
        super.remove(reason);
    }

    private static Vector3f toVector(Vec3 v) {
        return new Vector3f((float) v.x, (float) v.y, (float) v.z);
    }

    private static Vec3 toVec(Vector3f v) {
        return new Vec3(v.x, v.y, v.z);
    }

    public TripodPart tentaclePart() {
        return tentaclePart;
    }

    public TentacleGrab grab() {
        return grab;
    }

    public TentacleGrab.Phase grabPhase() {
        return TentacleGrab.Phase.values()[entityData.get(DATA_GRAB_PHASE)];
    }

    public boolean isGrabbing() {
        TentacleGrab.Phase phase = grabPhase();
        return phase == TentacleGrab.Phase.REACH || phase == TentacleGrab.Phase.LIFT;
    }

    public int grabTentacle() {
        return entityData.get(DATA_GRAB_TENTACLE);
    }

    /** Кончик щупальца в мире (для IK на клиенте). */
    public Vec3 grabTip() {
        return toVec(entityData.get(DATA_GRAB_TIP));
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        if (passenger instanceof Player player && owner != null && owner.equals(player.getUUID())) {
            return pilot() == null;
        }
        return cageCount() < WotwConfig.CAGE_CAPACITY.get();
    }

    /** Пленники машиной не управляют; пилот появится на M3. */
    @Override
    public LivingEntity getControllingPassenger() {
        return null;
    }

    @Override
    public boolean shouldRiderSit() {
        return false;
    }

    /** Пленник стоит на сиденье клетки; поднимаемый — на пути от точки захвата. */
    @Override
    protected void positionRider(Entity passenger, MoveFunction callback) {
        if (!hasPassenger(passenger)) {
            return;
        }
        boolean lifting = passenger.getId() == entityData.get(DATA_GRAB_VICTIM)
                && grabPhase() == TentacleGrab.Phase.LIFT;
        float progress = lifting ? entityData.get(DATA_GRAB_PROGRESS) : 1.0f;
        if (isPilot(passenger)) {
            // Пилот сидит в колпаке: глаза примерно на уровне иллюминаторов
            Vec3 seat = TripodGeometry.modelPoint(position(), TripodGeometry.PILOT_SEAT_PX, yHeadRot);
            callback.accept(passenger, seat.x, seat.y - passenger.getEyeHeight() + PILOT_EYE_RAISE, seat.z);
            passenger.resetFallDistance();
            return;
        }
        if (passenger.getId() == armHeldId()) {
            // Пойманный ручным щупальцем висит под кончиком
            Vec3 at = level().isClientSide ? armPosition(1.0f) : arm.position();
            Vec3 feet = at.subtract(0.0, ArmTentacle.HANG_DROP + passenger.getBbHeight(), 0.0);
            callback.accept(passenger, feet.x, feet.y, feet.z);
            passenger.resetFallDistance();
            return;
        }
        int seatIndex = 0;
        for (Entity other : getPassengers()) {
            if (other == passenger) {
                break;
            }
            seatIndex += isPilot(other) || other.getId() == armHeldId() ? 0 : 1;
        }
        Vec3 pos = grab.passengerPosition(passenger, seatIndex, progress,
                toVec(entityData.get(DATA_LIFT_START)));
        callback.accept(passenger, pos.x, pos.y, pos.z);
        passenger.resetFallDistance();
    }

    private void updateParts() {
        Vec3 base = position();
        float yaw = yBodyRot;
        hoodPart.moveCenterTo(base.add(0.0, (TripodGeometry.HOOD_BOTTOM + TripodGeometry.HOOD_TOP) * 0.5, 0.0));
        bodyPart.moveCenterTo(base.add(0.0, (TripodGeometry.BODY_BOTTOM + TripodGeometry.BODY_TOP) * 0.5, 0.0));

        Vector3d knee = new Vector3d();
        for (int leg = 0; leg < TripodGeometry.LEGS; leg++) {
            Vec3 hip = TripodGeometry.hip(base, leg, yaw);
            Vec3 foot = isDowned() ? TripodGeometry.restFoot(base, leg, yaw) : footPosition(leg, 1.0f);
            Vec3 ankle = foot.add(0.0, TripodGeometry.ANKLE, 0.0);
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
        Vec3 root = grab.root(grabTentacle());
        tentaclePart.moveCenterTo(isGrabbing() ? root.lerp(grabTip(), TENTACLE_PART_AT) : root);
        if (isDowned()) {
            float progress = fallProgress(0.0f);
            Vec3 dir = fallDirection();
            for (TripodPart part : parts) {
                part.moveCenterTo(TripodFall.apply(part.getBoundingBox().getCenter(), fallPivot(base), dir, progress));
            }
            layLegParts(base, yaw, dir, progress);
        }
    }

    /**
     * Хитбоксы ног лежащей машины — по той же укладке, что рисует клиент
     * ({@code TripodModel#layLegs}): прямая нога от бедра вниз к земле. Иначе
     * твёрдые части висели бы в воздухе невидимыми стенами.
     */
    private void layLegParts(Vec3 base, float yaw, Vec3 dir, float progress) {
        Vec3 pivot = fallPivot(base);
        double length = TripodGeometry.THIGH + TripodGeometry.SHIN;
        int count = THIGH_PARTS + 1 + SHIN_PARTS;
        for (int leg = 0; leg < TripodGeometry.LEGS; leg++) {
            Vec3 hipRest = TripodGeometry.hip(base, leg, yaw);
            Vec3 hip = TripodFall.apply(hipRest, pivot, dir, progress);
            Vec3 restDir = TripodFall.apply(TripodGeometry.restFoot(base, leg, yaw).subtract(hipRest), Vec3.ZERO, dir,
                    progress);
            Vec3 horizontal = new Vec3(restDir.x, 0.0, restDir.z);
            horizontal = horizontal.lengthSqr() < 1.0e-6 ? TripodGeometry.legDirection(leg, yaw) : horizontal.normalize();
            double drop = Mth.clamp((hip.y - pivot.y) / length, LAID_LEG_DIP, 0.95);
            Vec3 end = hip.add(horizontal.scale(length * Math.sqrt(1.0 - drop * drop))).add(0.0, -drop * length, 0.0);
            TripodPart[] list = legParts[leg];
            for (int i = 0; i < count; i++) {
                Vec3 laid = hip.lerp(end, (i + 0.5) / count);
                list[i].moveCenterTo(list[i].getBoundingBox().getCenter().lerp(laid, progress));
            }
        }
    }

    /**
     * Дикие машины друг друга не ранят. Захваченная игроком бьёт любые; дикая бьёт
     * захваченную, только когда та напала первой и стала её целью (ответ на удар, «улла»).
     */
    private boolean isSparedBy(DamageSource source) {
        if (!(source.getEntity() instanceof TripodEntity attacker) || attacker == this) {
            return false;
        }
        if (attacker.owner() != null) {
            return false;
        }
        return owner == null || attacker.getTarget() != this;
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return super.isInvulnerableTo(source) || isSparedBy(source);
    }

    public TripodPart hoodPart() {
        return hoodPart;
    }

    boolean hurtPart(TripodPart part, DamageSource source, float amount) {
        if (part.zone() == TripodDamage.Zone.TENTACLE) {
            if (!level().isClientSide && !isInvulnerableTo(source)) {
                grab.onTentacleHit();
                playHurtSound(source);
            }
            return true;
        }
        float scaled = amount * part.zone().multiplier();
        if (!part.zone().isLeg()) {
            return hurt(source, scaled);
        }
        if (level().isClientSide || isInvulnerableTo(source)) {
            return false;
        }
        if (downed) {
            return false;
        }
        damage.damageLeg(part.leg(), scaled);
        legs.setBroken(part.leg(), damage.isBroken(part.leg()));
        playHurtSound(source);
        if (source.getEntity() instanceof LivingEntity attacker) {
            setLastHurtByMob(attacker);
        }
        if (damage.brokenCount() >= 2) {
            knockDown(source);
        }
        return true;
    }

    /**
     * Корпус не умирает: последний удар (убит экипаж в колпаке) валит машину.
     * Сбитую машину нельзя добить — только починить или убрать командой (/kill).
     * В NeoForge 21.1 урон берётся из DamageContainer, параметр amount не меняет
     * итог: поэтому урон проходит целиком, а смертельный откатывается до 1 и валит машину
     * (проверка смерти в hurt идёт уже после этого метода).
     */
    @Override
    protected void actuallyHurt(DamageSource source, float amount) {
        boolean bypass = source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
        if (downed && !bypass) {
            return;
        }
        super.actuallyHurt(source, amount);
        if (!bypass && getHealth() <= 1.0f) {
            setHealth(1.0f);
            knockDown(source);
        }
    }

    /** Отладка: подбить ногу до нуля так же, как это сделал бы урон. */
    public void breakLeg(int leg, DamageSource source) {
        damage.damageLeg(leg, TripodDamage.LEG_MAX_HEALTH);
        legs.setBroken(leg, true);
        if (damage.brokenCount() >= 2) {
            knockDown(source);
        }
    }

    public String legHealthSummary() {
        return String.format("%.0f/%.0f/%.0f", damage.legHealth(0), damage.legHealth(1), damage.legHealth(2));
    }

    public void setHome(Vec3 pit, UUID cylinder) {
        home = pit;
        homeCylinder = cylinder;
    }

    /**
     * С полной клеткой (или с пленниками и без целей 10 с) машина идёт к своей яме
     * и сдаёт пленников марсианам. По роману марсиане питаются кровью живых людей.
     */
    private void returnPrisoners(ServerLevel level) {
        if (home == null || owner != null || cageCount() == 0) {
            idleWithPrisoners = 0;
            return;
        }
        idleWithPrisoners = getTarget() == null ? idleWithPrisoners + 1 : 0;
        boolean full = cageCount() >= WotwConfig.CAGE_CAPACITY.get();
        if (!full && idleWithPrisoners < RETURN_IDLE_TICKS) {
            return;
        }
        double dx = home.x - getX();
        double dz = home.z - getZ();
        if (dx * dx + dz * dz <= FEED_DISTANCE * FEED_DISTANCE) {
            feedMartians(level);
            return;
        }
        setTarget(null);
        heatRay.stop();
        if (stride.isDone() || stride.finalWaypoint() == null
                || stride.finalWaypoint().distanceToSqr(home) > FEED_DISTANCE * FEED_DISTANCE) {
            stride.moveTo(position(), home, 1.0);
        }
    }

    private void feedMartians(ServerLevel level) {
        List<LivingEntity> victims = new ArrayList<>();
        for (Entity prisoner : getPassengers()) {
            if (!isPilot(prisoner) && prisoner instanceof LivingEntity living) {
                victims.add(living);
            }
        }
        int fed = victims.size();
        grab.releasePrisoners();
        // Кормят именно выпущенных: клетка висит на ~23 блока выше хитбокса машины,
        // поиск вокруг хитбокса их не находил
        for (LivingEntity victim : victims) {
            victim.addTag(FED_TAG);
            victim.addEffect(new MobEffectInstance(MobEffects.WITHER, FEED_EFFECT_TICKS, 1));
            victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, FEED_EFFECT_TICKS, 3));
            victim.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, FEED_EFFECT_TICKS, 2));
        }
        if (homeCylinder != null && level.getEntity(homeCylinder) instanceof CylinderEntity cylinder) {
            cylinder.feed(level, fed);
        }
        idleWithPrisoners = 0;
        stride.stop();
        ulla();
    }

    /** Подкрепившиеся марсиане чинят машину. */
    public void nourish(float health) {
        setHealth(Math.min(getMaxHealth(), getHealth() + health));
    }

    /**
     * Ночью машина видит только то, что попало в луч фонаря или подошло вплотную;
     * днём — как обычно (проверка видимости остаётся за целевой задачей).
     */
    public boolean canSpot(LivingEntity entity) {
        if (entity.getTags().contains(FED_TAG)) {
            return false;
        }
        if (!TripodLamps.isNight(level()) || distanceToSqr(entity) < CLOSE_SIGHT * CLOSE_SIGHT) {
            return true;
        }
        return TripodLamps.illuminates(this, yHeadRot, level().getGameTime(), entity.getBoundingBox().getCenter());
    }

    /** Цель, ушедшая из луча, забывается не сразу; стрелявший по машине себя выдаёт. */
    private void trackTargetAtNight() {
        LivingEntity target = getTarget();
        if (target == null) {
            return;
        }
        if (canSpot(target) || target == getLastHurtByMob() && tickCount - getLastHurtByMobTimestamp() < MEMORY_TICKS) {
            targetSeenTick = tickCount;
        } else if (tickCount - targetSeenTick > MEMORY_TICKS) {
            setTarget(null);
        }
    }

    /** Стрелок демаскировал себя выстрелом: машина идёт на него и помнит его, даже ночью без света. */
    public void alertTo(LivingEntity source) {
        if (downed || source == getTarget()) {
            targetSeenTick = tickCount;
            return;
        }
        setTarget(source);
        targetSeenTick = tickCount;
    }

    /**
     * По роману марсиан убили земные бактерии. Через microbeDays дней после высадки
     * экипаж полдня болеет (машина слабеет и замедляется), потом умирает: машина
     * застывает стоя. Своих машин (пилот — игрок) это не касается.
     */
    private void tickMicrobes() {
        long now = level().getGameTime();
        if (landedAt == UNSET) {
            landedAt = now;
        }
        if (owner != null || downed || isLifeless()) {
            return;
        }
        if (now - landedAt >= microbeDeadline() + SICK_TICKS) {
            die();
        }
    }

    private long microbeDeadline() {
        return WotwConfig.MICROBE_DAYS.get() * TICKS_PER_DAY;
    }

    /** Отладка: состарить машину на ticks тиков (микробы). */
    public void age(long ticks) {
        landedAt = (landedAt == UNSET ? level().getGameTime() : landedAt) - ticks;
    }

    /** Болезнь экипажа 0…1: машина слабеет, ход замедляется. */
    public float sickness() {
        if (landedAt == UNSET || owner != null) {
            return 0.0f;
        }
        long sick = level().getGameTime() - landedAt - microbeDeadline();
        return Mth.clamp((float) sick / SICK_TICKS, 0.0f, 1.0f);
    }

    /** Экипаж мёртв: машина замирает стоя, луч и щупальца бездействуют, пленники выпущены. */
    private void die() {
        entityData.set(DATA_LIFELESS, true);
        entityData.set(DATA_RAY_BROKEN, true);
        heatRay.stop();
        grab.freeAll();
        setTarget(null);
        stride.stop();
        goalSelector.removeAllGoals(goal -> true);
        targetSelector.removeAllGoals(goal -> true);
    }

    public boolean isLifeless() {
        return entityData.get(DATA_LIFELESS);
    }

    public boolean isLimping() {
        return damage.brokenCount() == 1;
    }

    public boolean isDowned() {
        return entityData.get(DATA_FALL) > 0.0f;
    }

    public float fallProgress(float partialTick) {
        float progress = entityData.get(DATA_FALL);
        return progress >= 1.0f ? 1.0f : Math.min(1.0f, progress + partialTick / TripodFall.FALL_TICKS);
    }

    public Vec3 fallDirection() {
        Vector3f v = entityData.get(DATA_FALL_DIR);
        return new Vec3(v.x, 0.0, v.z);
    }

    /** Точка опоры падения — на земле под машиной, а не у основания корпуса. */
    public Vec3 fallPivot(Vec3 base) {
        return base.add(0.0, entityData.get(DATA_FALL_DIR).y, 0.0);
    }

    /** Машина падает: туда, где подбиты ноги, иначе вперёд по ходу колпака. */
    public void knockDown(DamageSource source) {
        if (downed || level().isClientSide) {
            return;
        }
        downed = true;
        fallTicks = 0;
        Vec3 dir = Vec3.ZERO;
        for (int i = 0; i < TripodGeometry.LEGS; i++) {
            if (damage.isBroken(i)) {
                dir = dir.add(TripodGeometry.legDirection(i, yBodyRot));
            }
        }
        if (dir.lengthSqr() < 1.0e-4) {
            dir = TripodGeometry.forward(yHeadRot);
        }
        dir = dir.normalize();
        double ground = 0.0;
        for (int i = 0; i < TripodGeometry.LEGS; i++) {
            ground += legs.foot(i).y / TripodGeometry.LEGS;
        }
        entityData.set(DATA_FALL_DIR, new Vector3f((float) dir.x, (float) (ground - getY()), (float) dir.z));
        heatRay.stop();
        entityData.set(DATA_RAY_BROKEN, true);
        grab.freeAll();
        setTarget(null);
        stride.stop();
        goalSelector.removeAllGoals(goal -> true);
        targetSelector.removeAllGoals(goal -> true);
        entityData.set(DATA_FALL, 1.0e-3f);
    }

    private void tickFall() {
        if (rising) {
            tickRise();
            return;
        }
        if (fallTicks >= TripodFall.FALL_TICKS) {
            return;
        }
        fallTicks++;
        float progress = (float) fallTicks / TripodFall.FALL_TICKS;
        entityData.set(DATA_FALL, progress);
        if (fallTicks == TripodFall.FALL_TICKS) {
            crash((ServerLevel) level());
        }
    }

    /** Починенная машина поднимается тем же движением, что и падала, только назад и медленнее. */
    private void tickRise() {
        fallTicks = Math.max(0, fallTicks - 1);
        entityData.set(DATA_FALL, Math.max(1.0e-3f, (float) fallTicks / TripodFall.FALL_TICKS));
        if (fallTicks > 0) {
            return;
        }
        rising = false;
        downed = false;
        // Починенная машина оживает, даже если её призвали без ИИ
        setNoAi(false);
        entityData.set(DATA_FALL, 0.0f);
        legs.reset(level(), position(), getYRot());
        if (owner == null) {
            registerGoals();
        }
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if ((downed || isLifeless()) && stack.isCorrectToolForDrops(Blocks.DIAMOND_ORE.defaultBlockState())) {
            if (!level().isClientSide && !player.getCooldowns().isOnCooldown(stack.getItem())) {
                salvage((ServerLevel) level(), player, stack, hand);
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (!(stack.getItem() instanceof RepairPartItem part)) {
            if (stack.isEmpty() && canPilot(player)) {
                if (!level().isClientSide) {
                    player.startRiding(this, true);
                    entityData.set(DATA_PILOT, player.getId());
                }
                return InteractionResult.sidedSuccess(level().isClientSide);
            }
            return super.mobInteract(player, hand);
        }
        if (level().isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!applyPart(player, part.subsystem())) {
            return InteractionResult.FAIL;
        }
        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        return InteractionResult.CONSUME;
    }

    /** Ставит деталь от имени игрока; последняя нужная деталь поднимает машину и делает игрока владельцем. */
    public boolean applyPart(Player player, RepairPartItem.Subsystem subsystem) {
        if (!repair(subsystem)) {
            player.displayClientMessage(Component.translatable(KEY_NOT_NEEDED), true);
            return false;
        }
        level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ANVIL_USE, getSoundSource(),
                1.0f, 0.8f + random.nextFloat() * 0.3f);
        ((ServerLevel) level()).sendParticles(ParticleTypes.ELECTRIC_SPARK, player.getX(), player.getEyeY(),
                player.getZ(), 12, 0.6, 0.6, 0.6, 0.2);
        if (isLifeless() && canRise()) {
            // Мёртвую от микробов машину забирает тот, кто вставил новый генератор
            entityData.set(DATA_LIFELESS, false);
            owner = player.getUUID();
            setNoAi(false);
            player.displayClientMessage(Component.translatable(KEY_RISING), true);
        } else if (downed && !rising && canRise()) {
            owner = player.getUUID();
            rising = true;
            player.displayClientMessage(Component.translatable(KEY_RISING), true);
        } else {
            player.displayClientMessage(repairStatus(), true);
        }
        return true;
    }

    /**
     * Разборка обломка киркой (железной и лучше): куски марсианского сплава, иногда
     * деталь ремонта; после SALVAGE_TOTAL заходов обломок разобран, последним выпадает
     * ручной тепловой луч.
     */
    private void salvage(ServerLevel level, Player player, ItemStack tool, InteractionHand hand) {
        player.getCooldowns().addCooldown(tool.getItem(), SALVAGE_COOLDOWN);
        tool.hurtAndBreak(SALVAGE_TOOL_WEAR, player, p -> p.broadcastBreakEvent(hand));
        salvaged++;
        Vec3 at = player.position().add(player.getViewVector(1.0f).scale(1.5)).add(0.0, 1.0, 0.0);
        drop(level, at, new ItemStack(WotwItems.MARTIAN_ALLOY_SCRAP.get(), 1 + random.nextInt(3)));
        if (random.nextFloat() < SALVAGE_PART_CHANCE) {
            Item part = switch (random.nextInt(3)) {
                case 0 -> WotwItems.JOINT_ASSEMBLY.get();
                case 1 -> WotwItems.ARMOR_PLATE.get();
                default -> WotwItems.RAY_GENERATOR.get();
            };
            drop(level, at, new ItemStack(part));
        }
        level.playSound(null, at.x, at.y, at.z, SoundEvents.ANVIL_HIT, getSoundSource(), 1.0f,
                0.7f + random.nextFloat() * 0.3f);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 14, 0.4, 0.4, 0.4, 0.2);
        if (salvaged >= SALVAGE_TOTAL) {
            drop(level, at, new ItemStack(WotwItems.HAND_HEAT_RAY.get()));
            drop(level, at, new ItemStack(WotwItems.MARTIAN_ALLOY_SCRAP.get(), 3 + random.nextInt(4)));
            level.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 2.0, getZ(), 40, 4.0, 2.0, 4.0, 0.05);
            level.playSound(null, getX(), getY(), getZ(), SoundEvents.GENERIC_EXPLODE, getSoundSource(),
                    2.0f, 1.2f);
            grab.freeAll();
            discard();
        } else {
            player.displayClientMessage(Component.translatable(KEY_SALVAGE, salvaged, SALVAGE_TOTAL), true);
        }
    }

    private static void drop(ServerLevel level, Vec3 at, ItemStack stack) {
        ItemEntity item = new ItemEntity(level, at.x, at.y, at.z, stack);
        item.setDefaultPickUpDelay();
        level.addFreshEntity(item);
    }

    /** @return деталь пошла в дело (было что чинить) */
    private boolean repair(RepairPartItem.Subsystem subsystem) {
        switch (subsystem) {
            case LEG -> {
                int worst = -1;
                for (int i = 0; i < TripodGeometry.LEGS; i++) {
                    if (damage.legHealth(i) < TripodDamage.LEG_MAX_HEALTH
                            && (worst < 0 || damage.legHealth(i) < damage.legHealth(worst))) {
                        worst = i;
                    }
                }
                if (worst < 0) {
                    return false;
                }
                damage.repairLeg(worst);
                legs.setBroken(worst, false);
                return true;
            }
            case HULL -> {
                if (getHealth() >= getMaxHealth()) {
                    return false;
                }
                setHealth(Math.min(getMaxHealth(), getHealth() + PLATE_REPAIR));
                return true;
            }
            case HEAT_RAY -> {
                if (!isRayBroken()) {
                    return false;
                }
                entityData.set(DATA_RAY_BROKEN, false);
                return true;
            }
        }
        return false;
    }

    /** Терминал связи берёт любую стоящую машину без пилота, кроме чужой. */
    public boolean canLink(Player player) {
        return isAlive() && !downed && !rising && !isLifeless() && pilot() == null
                && (owner == null || owner.equals(player.getUUID()));
    }

    /** Сделать игрока владельцем и посадить пилотом (терминал связи и отладка). */
    public boolean linkPilot(Player player) {
        owner = player.getUUID();
        goalSelector.removeAllGoals(goal -> true);
        targetSelector.removeAllGoals(goal -> true);
        setTarget(null);
        if (!canPilot(player)) {
            return false;
        }
        player.startRiding(this, true);
        entityData.set(DATA_PILOT, player.getId());
        return true;
    }

    /** Сесть может только владелец поднятой машины, и только один пилот. */
    public boolean canPilot(Player player) {
        return owner != null && owner.equals(player.getUUID()) && !downed && pilot() == null
                && !player.isPassenger();
    }

    public Player pilot() {
        int id = entityData.get(DATA_PILOT);
        if (id < 0) {
            return null;
        }
        Entity entity = level().getEntity(id);
        return entity instanceof Player player && entity.getVehicle() == this ? player : null;
    }

    public boolean isPilot(Entity entity) {
        return entity != null && entity.getId() == entityData.get(DATA_PILOT);
    }

    /** Пленники в клетке — все пассажиры, кроме пилота и того, кто висит на ручном щупальце. */
    public int cageCount() {
        int count = 0;
        for (Entity passenger : getPassengers()) {
            count += isPilot(passenger) || passenger.getId() == armHeldId() ? 0 : 1;
        }
        return count;
    }

    public int smokeCooldown() {
        return entityData.get(DATA_SMOKE_COOLDOWN);
    }

    void startSmokeCooldown(int ticks) {
        entityData.set(DATA_SMOKE_COOLDOWN, ticks);
    }

    public TripodPilot pilotControls() {
        return pilotInput;
    }

    /**
     * Владелец среди пассажиров — всегда пилот. Нужно при входе в мир: игрок, вышедший
     * из игры в кабине, возвращается в неё заново, а id сущности у него уже другой.
     */
    @Override
    protected void addPassenger(Entity passenger) {
        super.addPassenger(passenger);
        if (!level().isClientSide && passenger instanceof Player player && owner != null
                && owner.equals(player.getUUID()) && pilot() == null) {
            entityData.set(DATA_PILOT, player.getId());
        }
    }

    @Override
    protected void removePassenger(Entity passenger) {
        super.removePassenger(passenger);
        // Клиент при смене пассажиров снимает и сажает всех заново — пилота сбрасывает только сервер
        if (!level().isClientSide && isPilot(passenger)) {
            entityData.set(DATA_PILOT, -1);
        }
    }

    /**
     * Пилот выходит на землю рядом с основанием, а не падает из колпака. Пленник остаётся,
     * где был (из клетки спускается медленным падением), но не ниже поверхности: верх хитбокса
     * присевшей машины — под землёй, и ванильная точка спешивания хоронила его в грунте.
     */
    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        if (!isPilot(passenger)) {
            Vec3 at = passenger.position();
            TripodTerrain.Surface ground = TripodTerrain.sample(level(), at.x, at.z);
            return ground != null && at.y < ground.ground() ? new Vec3(at.x, ground.ground(), at.z) : at;
        }
        Vec3 spot = position().add(TripodGeometry.forward(yBodyRot).scale(PILOT_EXIT_DISTANCE));
        TripodTerrain.Surface ground = TripodTerrain.sample(level(), spot.x, spot.z);
        return new Vec3(spot.x, ground != null ? ground.ground() : getY(), spot.z);
    }

    public boolean canRise() {
        return damage.brokenCount() == 0 && getHealth() >= getMaxHealth() * RISE_HEALTH_FRACTION;
    }

    public boolean isRayBroken() {
        return entityData.get(DATA_RAY_BROKEN);
    }

    public UUID owner() {
        return owner;
    }

    /** Что ещё нужно сбитой машине: ноги, корпус, луч. */
    private Component repairStatus() {
        int need = damage.brokenCount();
        int hull = Math.round(getHealth() / getMaxHealth() * 100);
        return Component.translatable(KEY_STATUS, need, hull, Math.round(RISE_HEALTH_FRACTION * 100),
                Component.translatable(isRayBroken() ? KEY_RAY_BROKEN : KEY_RAY_OK));
    }

    /** Опустившаяся стопа давит того, кто под ней, и отбрасывает стоящих рядом. */
    private void stomp(ServerLevel level, int leg) {
        Vec3 foot = legs.foot(leg);
        AABB zone = new AABB(foot, foot).inflate(STOMP_RADIUS, 1.5, STOMP_RADIUS).move(0.0, 0.5, 0.0);
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, zone,
                e -> e != this && e.getVehicle() != this && e.isAlive())) {
            Vec3 away = victim.position().subtract(foot).multiply(1.0, 0.0, 1.0);
            double distance = away.length();
            if (distance < STOMP_CRUSH_RADIUS) {
                victim.hurt(damageSources().mobAttack(this), STOMP_DAMAGE);
            }
            Vec3 push = distance < 1.0e-3 ? new Vec3(1.0, 0.0, 0.0) : away.scale(1.0 / distance);
            victim.push(push.x * STOMP_PUSH, 0.35, push.z * STOMP_PUSH);
            victim.hurtMarked = true;
        }
    }

    /** Удар о землю: грохот, пыль и обломки, придавленные под колпаком. */
    private void crash(ServerLevel level) {
        Vec3 dir = fallDirection();
        Vec3 hood = fallPivot(position()).add(dir.scale((CRUSH_FROM + CRUSH_TO) * 0.5));
        level.playSound(null, hood.x, hood.y, hood.z, WotwSounds.TRIPOD_STEP.get(), getSoundSource(), 1.0f, 0.5f);
        level.playSound(null, hood.x, hood.y, hood.z, SoundEvents.GENERIC_EXPLODE, getSoundSource(), 4.0f,
                0.6f);
        for (double d = CRUSH_FROM; d <= CRUSH_TO; d += 2.0) {
            Vec3 p = fallPivot(position()).add(dir.scale(d));
            level.sendParticles(ParticleTypes.EXPLOSION, p.x, p.y + 1.0, p.z, 1, 1.0, 0.5, 1.0, 0.0);
            level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, p.x, p.y + 1.0, p.z, 2, 1.5, 0.5, 1.5, 0.02);
        }
        AABB zone = new AABB(position(), position().add(dir.scale(CRUSH_TO))).inflate(CRUSH_HALF_WIDTH, 4.0,
                CRUSH_HALF_WIDTH);
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, zone, e -> e != this)) {
            Vec3 rel = victim.position().subtract(position());
            double along = rel.x * dir.x + rel.z * dir.z;
            double side = Math.abs(rel.x * dir.z - rel.z * dir.x);
            if (along >= CRUSH_FROM && along <= CRUSH_TO && side <= CRUSH_HALF_WIDTH) {
                victim.hurt(damageSources().fallingBlock(this), CRUSH_DAMAGE);
            }
        }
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
        probe.save(tag);
        tag.putBoolean(TAG_DOWNED, downed);
        tag.putInt("Salvaged", salvaged);
        tag.putBoolean(TAG_RAY_BROKEN, isRayBroken());
        tag.putLong("LandedAt", landedAt);
        tag.putBoolean("Lifeless", isLifeless());
        if (home != null) {
            tag.putDouble("HomeX", home.x);
            tag.putDouble("HomeY", home.y);
            tag.putDouble("HomeZ", home.z);
        }
        if (homeCylinder != null) {
            tag.putUUID("HomeCylinder", homeCylinder);
        }
        if (owner != null) {
            tag.putUUID(TAG_OWNER, owner);
        }
        Vec3 dir = fallDirection();
        tag.putFloat(TAG_FALL_DIR, (float) Math.toDegrees(Math.atan2(dir.z, dir.x)));
        tag.putFloat(TAG_FALL_PIVOT, entityData.get(DATA_FALL_DIR).y);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        probe.load(tag);
        damage.load(tag);
        for (int i = 0; i < TripodGeometry.LEGS; i++) {
            legs.setBroken(i, damage.isBroken(i));
        }
        entityData.set(DATA_RAY_BROKEN, tag.getBoolean(TAG_RAY_BROKEN));
        salvaged = tag.getInt("Salvaged");
        if (tag.contains("LandedAt") && tag.getLong("LandedAt") != -1L) {
            landedAt = tag.getLong("LandedAt");
        }
        if (tag.getBoolean("Lifeless")) {
            entityData.set(DATA_LIFELESS, true);
            goalSelector.removeAllGoals(goal -> true);
            targetSelector.removeAllGoals(goal -> true);
        }
        if (tag.contains("HomeX")) {
            home = new Vec3(tag.getDouble("HomeX"), tag.getDouble("HomeY"), tag.getDouble("HomeZ"));
        }
        if (tag.hasUUID("HomeCylinder")) {
            homeCylinder = tag.getUUID("HomeCylinder");
        }
        if (tag.hasUUID(TAG_OWNER)) {
            owner = tag.getUUID(TAG_OWNER);
            goalSelector.removeAllGoals(goal -> true);
            targetSelector.removeAllGoals(goal -> true);
        }
        if (tag.getBoolean(TAG_DOWNED)) {
            double angle = Math.toRadians(tag.getFloat(TAG_FALL_DIR));
            entityData.set(DATA_FALL_DIR, new Vector3f((float) Math.cos(angle), tag.getFloat(TAG_FALL_PIVOT),
                    (float) Math.sin(angle)));
            downed = true;
            fallTicks = TripodFall.FALL_TICKS;
            entityData.set(DATA_FALL, 1.0f);
            goalSelector.removeAllGoals(goal -> true);
            targetSelector.removeAllGoals(goal -> true);
            // Сохранились посреди подъёма: деталь уже стоит, без этого машина лежала бы вечно
            rising = owner != null && canRise();
        }
    }

    /** Центр колена по хитбоксу ноги: и на сервере, и на клиенте. */
    public Vec3 kneePosition(int leg) {
        return legParts[leg][THIGH_PARTS].getBoundingBox().getCenter();
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return WotwSounds.TRIPOD_AMBIENT.get();
    }

    @Override
    public int getAmbientSoundInterval() {
        return AMBIENT_INTERVAL;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return WotwSounds.TRIPOD_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return null;
    }

    /** Позиция приходит каждый тик, сглаживает её интерполяция рендера. */
    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps, boolean teleport) {
        super.lerpTo(x, y, z, yRot, xRot, 1, teleport);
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
        AABB box = getBoundingBox()
                .inflate(RENDER_RADIUS, 0.0, RENDER_RADIUS)
                .expandTowards(0.0, RENDER_HEIGHT - HEIGHT, 0.0);
        if (isDowned()) {
            box = box.inflate(TripodGeometry.EYE_HEIGHT + RENDER_RADIUS, 0.0, TripodGeometry.EYE_HEIGHT + RENDER_RADIUS);
        }
        // Камера на щупальце видна, даже когда сама машина вне кадра
        if (probeState() != TentacleTip.State.STOWED) {
            box = box.minmax(new AABB(probePosition(), probePosition()).inflate(1.0));
        }
        if (armState() != TentacleTip.State.STOWED) {
            box = box.minmax(new AABB(armPosition(), armPosition()).inflate(1.0));
        }
        // Луч виден, даже когда сама машина вне кадра
        return beamState() == HeatRay.State.FIRING ? box.minmax(new AABB(beamEnd(), beamEnd())) : box;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        double max = RENDER_DISTANCE_BLOCKS * getViewScale();
        return distance < max * max;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // Сбитая машина не шевелит щупальцами: они обмякают (TripodModel#hangLimp)
        controllers.add(new AnimationController<>(this, "idle", 10,
                state -> isDowned() || isLifeless() ? PlayState.STOP : state.setAndContinue(IDLE)));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
