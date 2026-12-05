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
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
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
import ru.ban.wotw.world.RedWeed;

/**
 * Марсианский цилиндр. Падает с зелёным следом, при ударе роет кратер (постепенно,
 * только при mobGriefing), остывает, светясь от жара, отвинчивает крышку; выползают
 * марсиане и собирают машину. Убить всех до конца сборки — вторжение сорвано,
 * иначе один из них садится в машину и та выходит из ямы.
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
    /** Низ цилиндра над дном воронки, блоки. */
    private static final double BURY_LIFT = 0.5;
    private static final int SETTLE_SCAN = 32;
    private static final DustParticleOptions GREEN_TRAIL = new DustParticleOptions(new Vector3f(0.4f, 1.0f, 0.5f), 4.0f);

    private static final EntityDataAccessor<Byte> DATA_STATE =
            SynchedEntityData.defineId(CylinderEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Float> DATA_PROGRESS =
            SynchedEntityData.defineId(CylinderEntity.class, EntityDataSerializers.FLOAT);

    public static final String KEY_FOILED = "message.wotw.invasion.foiled";
    private static final int MIN_MARTIANS = 2;
    private static final int FEED_ASSEMBLY_TICKS = 300;
    private static final double FEED_HEAL_RADIUS = 64.0;
    private static final float FEED_HEAL = 100.0f;
    private static final int RED_WEED_INTERVAL = 60;
    private static final int RED_WEED_RADIUS = 24;
    private static final int RED_WEED_ATTEMPTS = 6;
    private static final int MAX_MARTIANS = 3;
    private static final double FOIL_NOTICE_RANGE = 128.0;

    private Vec3 target;
    private final java.util.List<java.util.UUID> martians = new java.util.ArrayList<>();
    private boolean foiled;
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
                if (stateTicks == 1) {
                    releaseMartians(level);
                }
                if (stateTicks % 20 == 0 && aliveMartians(level) == 0) {
                    foil(level);
                    return;
                }
                if (stateTicks % 30 == 0) {
                    Vec3 work = target != null ? target : position();
                    level.playSound(null, BlockPos.containing(work), SoundEvents.ANVIL_USE, SoundSource.HOSTILE,
                            1.5f, 0.4f + random.nextFloat() * 0.2f);
                    level.sendParticles(ParticleTypes.ELECTRIC_SPARK, work.x, work.y + 1.0, work.z, 10, 1.5, 0.8, 1.5,
                            0.2);
                }
                if (advance(WotwConfig.ASSEMBLY_TICKS.get(), State.DONE)) {
                    emergeTripod(level);
                }
            }
            case DONE -> {
            }
        }
        // Вокруг вскрытого цилиндра расползается красная трава (если не сорвано)
        if ((state() == State.OPEN || state() == State.DONE && !foiled) && stateTicks % RED_WEED_INTERVAL == 0
                && target != null) {
            RedWeed.seed(level, BlockPos.containing(target), RED_WEED_RADIUS, RED_WEED_ATTEMPTS, random);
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
        // По роману цилиндр почти целиком зарыт: лежит наклонно на дне воронки, над краем — только верх
        setPos(target.x, target.y - depth + BURY_LIFT, target.z);
        setXRot(REST_PITCH);
        setDeltaMovement(Vec3.ZERO);
        if (BlockEditBudget.mayGrief(level, this)) {
            crater = new CraterGenerator(level, BlockPos.containing(target).below(), radius, depth, random);
        } else {
            craterDone = true;
            settle(level);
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
        if (craterDone) {
            settle(level);
        }
    }

    /**
     * Кладёт цилиндр на настоящее дно: воронка могла упереться в бедрок, а без
     * mobGriefing её нет вовсе — иначе цилиндр торчал бы из сплошного грунта,
     * а марсиане появлялись бы внутри блоков.
     */
    private void settle(ServerLevel level) {
        BlockPos.MutableBlockPos pos = BlockPos.containing(getX(), getY() + RADIUS * 2, getZ()).mutable();
        int bottom = Math.max(level.getMinBuildHeight(), pos.getY() - SETTLE_SCAN);
        while (pos.getY() > bottom && !level.getBlockState(pos).blocksMotion()) {
            pos.move(0, -1, 0);
        }
        setPos(getX(), pos.getY() + 1.0 + BURY_LIFT, getZ());
    }

    /** Из вскрытого цилиндра выползают 2–3 марсианина и копошатся в яме. */
    private void releaseMartians(ServerLevel level) {
        int count = MIN_MARTIANS + random.nextInt(MAX_MARTIANS - MIN_MARTIANS + 1);
        Vec3 lid = lidPosition();
        BlockPos home = BlockPos.containing(target != null ? target : position());
        for (int i = 0; i < count; i++) {
            MartianEntity martian = WotwEntities.MARTIAN.get().create(level);
            if (martian == null) {
                continue;
            }
            martian.moveTo(lid.x + random.nextGaussian(), lid.y, lid.z + random.nextGaussian(), random.nextFloat() * 360,
                    0.0f);
            // Не внутри блоков: крышка бывает вровень с грунтом
            for (int up = 0; up < 8 && !level.noCollision(martian); up++) {
                martian.setPos(martian.getX(), martian.getY() + 1.0, martian.getZ());
            }
            martian.setHome(home);
            level.addFreshEntity(martian);
            martians.add(martian.getUUID());
        }
    }

    private int aliveMartians(ServerLevel level) {
        martians.removeIf(id -> !(level.getEntity(id) instanceof MartianEntity m) || !m.isAlive());
        return martians.size();
    }

    /** Все марсиане убиты до конца сборки: машины не будет. */
    private void foil(ServerLevel level) {
        setState(State.DONE);
        foiled = true;
        Vec3 at = target != null ? target : position();
        for (ServerPlayer player : level.getPlayers(p -> p.distanceToSqr(at) < FOIL_NOTICE_RANGE * FOIL_NOTICE_RANGE)) {
            player.displayClientMessage(Component.translatable(KEY_FOILED), true);
        }
    }

    private void emergeTripod(ServerLevel level) {
        // Один марсианин садится в собранную машину
        for (java.util.UUID id : martians) {
            if (level.getEntity(id) instanceof MartianEntity pilot && pilot.isAlive()) {
                pilot.discard();
                break;
            }
        }
        TripodEntity tripod = WotwEntities.TRIPOD.get().create(level);
        if (tripod == null) {
            return;
        }
        Vec3 pos = target != null ? target : position();
        tripod.moveTo(pos.x, pos.y, pos.z, getYRot(), 0.0f);
        tripod.setHome(pos, getUUID());
        level.addFreshEntity(tripod);
        tripod.hoot();
    }

    /**
     * Машина сдала пленников: марсиане кормятся — сборка ускоряется, машины рядом
     * чинятся, вокруг ямы буйно растёт красная трава.
     */
    public void feed(ServerLevel level, int prisoners) {
        if (prisoners <= 0 || foiled) {
            return;
        }
        if (state() == State.OPEN) {
            stateTicks += FEED_ASSEMBLY_TICKS * prisoners;
        }
        Vec3 at = target != null ? target : position();
        for (TripodEntity tripod : level.getEntitiesOfClass(TripodEntity.class,
                new AABB(at, at).inflate(FEED_HEAL_RADIUS), t -> !t.isDowned())) {
            tripod.nourish(FEED_HEAL * prisoners);
        }
        RedWeed.seed(level, BlockPos.containing(at), RED_WEED_RADIUS, RED_WEED_ATTEMPTS * 4 * prisoners, random);
        level.playSound(null, BlockPos.containing(at), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 3.0f, 0.5f);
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
        foiled = tag.getBoolean("Foiled");
        martians.clear();
        tag.getList("Martians", net.minecraft.nbt.Tag.TAG_INT_ARRAY)
                .forEach(t -> martians.add(net.minecraft.nbt.NbtUtils.loadUUID(t)));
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
        tag.putBoolean("Foiled", foiled);
        net.minecraft.nbt.ListTag ids = new net.minecraft.nbt.ListTag();
        martians.forEach(id -> ids.add(net.minecraft.nbt.NbtUtils.createUUID(id)));
        tag.put("Martians", ids);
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
