package ru.ban.wotw.entity;

import java.util.function.Predicate;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import ru.ban.wotw.WotwEntities;
import ru.ban.wotw.WotwItems;
import ru.ban.wotw.WotwSounds;
import ru.ban.wotw.config.WotwConfig;
import ru.ban.wotw.item.ShellItem;

/**
 * Полевая пушка. Расчёт садится ПКМ, мышь наводит ствол (поворот тяжёлый,
 * возвышение −5…+45°), прыжок — выстрел, Shift — слезть. Снаряд берётся из
 * инвентаря стрелка: тот, что в руке, иначе фугас, иначе шрапнель.
 * Выстрел демаскирует пушку: триножники поблизости берут стрелка в цель.
 */
public class FieldGunEntity extends Entity {
    /** Цапфы и длина ствола — как в tools/model/gen_field_gun.py (14 px и 28 px). */
    public static final double TRUNNION_Y = 14.0 / 16.0;
    public static final double BARREL_LENGTH = 28.0 / 16.0;
    public static final float MIN_PITCH = -5.0f;
    public static final float MAX_PITCH = 45.0f;
    public static final double SHELL_SPEED = 3.0;
    /** Сопротивление воздуха снаряда за тик (как у ThrowableProjectile). */
    public static final double SHELL_DRAG = 0.99;

    private static final float YAW_RATE = 3.0f;
    private static final float PITCH_RATE = 2.0f;
    private static final float MAX_HEALTH = 40.0f;
    private static final double SEAT_BACK = 1.9;
    private static final double DEMASK_RADIUS = 192.0;
    private static final byte EVENT_FIRE = 70;
    private static final int RECOIL_TICKS = 12;
    private static final double GRAVITY = 0.08;

    private static final EntityDataAccessor<Float> DATA_YAW =
            SynchedEntityData.defineId(FieldGunEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_PITCH =
            SynchedEntityData.defineId(FieldGunEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_RELOAD =
            SynchedEntityData.defineId(FieldGunEntity.class, EntityDataSerializers.INT);
    /** 0 — пусто, иначе ordinal снаряда + 1. */
    private static final EntityDataAccessor<Byte> DATA_AMMO =
            SynchedEntityData.defineId(FieldGunEntity.class, EntityDataSerializers.BYTE);

    private float health = MAX_HEALTH;
    private boolean wasJumping;
    private float yawO;
    private float pitchO;
    private int recoil;

    public FieldGunEntity(EntityType<? extends FieldGunEntity> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_YAW, 0.0f);
        builder.define(DATA_PITCH, 0.0f);
        builder.define(DATA_RELOAD, 0);
        builder.define(DATA_AMMO, (byte) 0);
    }

    public void setAim(float yaw, float pitch) {
        entityData.set(DATA_YAW, Mth.wrapDegrees(yaw));
        entityData.set(DATA_PITCH, Mth.clamp(pitch, MIN_PITCH, MAX_PITCH));
        yawO = yaw;
        pitchO = pitch;
    }

    public float aimYaw(float partialTick) {
        return Mth.rotLerp(partialTick, yawO, entityData.get(DATA_YAW));
    }

    /** Возвышение ствола в градусах, вверх положительно. */
    public float aimPitch(float partialTick) {
        return Mth.lerp(partialTick, pitchO, entityData.get(DATA_PITCH));
    }

    public ShellItem.Kind loaded() {
        int ammo = entityData.get(DATA_AMMO);
        return ammo == 0 ? null : ShellItem.Kind.values()[ammo - 1];
    }

    /** Доля перезарядки 0…1 (1 — готово или нечего заряжать). */
    public float reloadProgress() {
        int total = WotwConfig.FIELD_GUN_RELOAD_TICKS.get();
        return 1.0f - Mth.clamp(entityData.get(DATA_RELOAD) / (float) total, 0.0f, 1.0f);
    }

    public boolean isReloading() {
        return entityData.get(DATA_RELOAD) > 0;
    }

    /** Откат ствола после выстрела 0…1 (только клиент). */
    public float recoil(float partialTick) {
        return recoil <= 0 ? 0.0f : Mth.clamp((recoil - partialTick) / RECOIL_TICKS, 0.0f, 1.0f);
    }

    public static Vec3 barrelDirection(float yaw, float pitch) {
        return Vec3.directionFromRotation(-pitch, yaw);
    }

    public Vec3 muzzle(float partialTick) {
        Vec3 base = getPosition(partialTick).add(0.0, TRUNNION_Y, 0.0);
        return base.add(barrelDirection(aimYaw(partialTick), aimPitch(partialTick)).scale(BARREL_LENGTH));
    }

    @Override
    public void tick() {
        yawO = entityData.get(DATA_YAW);
        pitchO = entityData.get(DATA_PITCH);
        super.tick();
        if (recoil > 0) {
            recoil--;
        }
        Vec3 motion = getDeltaMovement();
        if (!onGround()) {
            motion = motion.add(0.0, -GRAVITY, 0.0);
        }
        move(MoverType.SELF, motion);
        setDeltaMovement(motion.multiply(0.5, 0.98, 0.5));
        if (level() instanceof ServerLevel server) {
            tickCrew(server);
        }
    }

    private void tickCrew(ServerLevel level) {
        Player gunner = getFirstPassenger() instanceof Player p ? p : null;
        int reload = entityData.get(DATA_RELOAD);
        if (reload > 0) {
            entityData.set(DATA_RELOAD, reload - 1);
        } else if (loaded() == null && gunner != null) {
            load(gunner);
        }
        if (gunner == null) {
            wasJumping = false;
            return;
        }
        float yaw = entityData.get(DATA_YAW);
        float pitch = entityData.get(DATA_PITCH);
        float wantedPitch = Mth.clamp(-gunner.getXRot(), MIN_PITCH, MAX_PITCH);
        entityData.set(DATA_YAW, Mth.wrapDegrees(Mth.approachDegrees(yaw, gunner.getYRot(), YAW_RATE)));
        entityData.set(DATA_PITCH, Mth.approach(pitch, wantedPitch, PITCH_RATE));
        setYRot(entityData.get(DATA_YAW));
        boolean jumping = gunner.jumping;
        if (jumping && !wasJumping) {
            fire(level, gunner);
        }
        wasJumping = jumping;
    }

    /** Берёт снаряд у стрелка: из руки, иначе фугас, иначе шрапнель; в творческом — без расхода. */
    private void load(Player gunner) {
        ShellItem.Kind kind = null;
        ItemStack hand = gunner.getMainHandItem();
        if (hand.getItem() instanceof ShellItem shell) {
            kind = shell.kind();
            consume(gunner, hand);
        } else {
            for (ShellItem.Kind candidate : ShellItem.Kind.values()) {
                ItemStack stack = find(gunner, candidate);
                if (stack != null) {
                    kind = candidate;
                    consume(gunner, stack);
                    break;
                }
            }
        }
        if (kind == null && gunner.getAbilities().instabuild) {
            kind = ShellItem.Kind.HIGH_EXPLOSIVE;
        }
        if (kind != null) {
            entityData.set(DATA_AMMO, (byte) (kind.ordinal() + 1));
            playSound(WotwSounds.FIELD_GUN_LOAD.get(), 1.0f, 1.0f);
        }
    }

    private static ItemStack find(Player player, ShellItem.Kind kind) {
        Predicate<ItemStack> match = s -> s.getItem() instanceof ShellItem shell && shell.kind() == kind;
        for (ItemStack stack : player.getInventory().items) {
            if (match.test(stack)) {
                return stack;
            }
        }
        return null;
    }

    private static void consume(Player player, ItemStack stack) {
        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
    }

    private void fire(ServerLevel level, Player gunner) {
        ShellItem.Kind kind = loaded();
        if (kind == null || isReloading()) {
            return;
        }
        float yaw = entityData.get(DATA_YAW);
        float pitch = entityData.get(DATA_PITCH);
        Vec3 dir = barrelDirection(yaw, pitch);
        Vec3 muzzle = position().add(0.0, TRUNNION_Y, 0.0).add(dir.scale(BARREL_LENGTH));
        ShellEntity shell = new ShellEntity(WotwEntities.SHELL.get(), gunner, muzzle, kind, level);
        shell.setDeltaMovement(dir.scale(SHELL_SPEED));
        level.addFreshEntity(shell);
        entityData.set(DATA_AMMO, (byte) 0);
        entityData.set(DATA_RELOAD, WotwConfig.FIELD_GUN_RELOAD_TICKS.get());
        playSound(WotwSounds.FIELD_GUN_FIRE.get(), 1.0f, 0.95f + random.nextFloat() * 0.1f);
        level.broadcastEntityEvent(this, EVENT_FIRE);
        // Пушку легко откатывает назад
        setDeltaMovement(getDeltaMovement().add(dir.x * -0.25, 0.0, dir.z * -0.25));
        demask(level, gunner);
    }

    /** Вспышку и грохот выстрела видно и слышно: триножники рядом идут на стрелка. */
    private void demask(ServerLevel level, LivingEntity gunner) {
        for (TripodEntity tripod : level.getEntitiesOfClass(TripodEntity.class, getBoundingBox().inflate(DEMASK_RADIUS),
                t -> t.isAlive() && !t.isDowned())) {
            tripod.alertTo(gunner);
        }
    }

    /**
     * Возвышение (настильная дуга), при котором снаряд пролетит над точкой цели
     * на её высоте; модель полёта та же, что у снаряда. null — не достать.
     */
    public static Float elevationFor(Vec3 from, Vec3 target) {
        double distance = Math.hypot(target.x - from.x, target.z - from.z);
        float low = MIN_PITCH;
        float high = MAX_PITCH;
        if (heightAt(high, distance) < target.y - from.y) {
            return null;
        }
        for (int i = 0; i < 24; i++) {
            float mid = (low + high) * 0.5f;
            if (heightAt(mid, distance) < target.y - from.y) {
                low = mid;
            } else {
                high = mid;
            }
        }
        return (low + high) * 0.5f;
    }

    private static double heightAt(float pitch, double distance) {
        double rad = Math.toRadians(pitch);
        double vh = Math.cos(rad) * SHELL_SPEED;
        double vy = Math.sin(rad) * SHELL_SPEED;
        double x = 0.0;
        double y = 0.0;
        for (int t = 0; t < 400; t++) {
            double nx = x + vh;
            double ny = y + vy;
            if (nx >= distance) {
                return y + (ny - y) * (distance - x) / vh;
            }
            x = nx;
            y = ny;
            vh *= SHELL_DRAG;
            vy = vy * SHELL_DRAG - ShellEntity.GRAVITY;
        }
        return Double.NEGATIVE_INFINITY;
    }

    /** Отладка: навестись на точку и выстрелить от имени стрелка (заряжает фугас, если пусто). */
    public boolean debugFire(Player shooter, Vec3 target) {
        Vec3 trunnion = position().add(0.0, TRUNNION_Y, 0.0);
        Float pitch = elevationFor(trunnion, target);
        if (pitch == null || !(level() instanceof ServerLevel server)) {
            return false;
        }
        float yaw = (float) (Mth.atan2(target.z - getZ(), target.x - getX()) * Mth.RAD_TO_DEG) - 90.0f;
        setAim(yaw, pitch);
        setYRot(yaw);
        if (loaded() == null) {
            entityData.set(DATA_AMMO, (byte) (ShellItem.Kind.HIGH_EXPLOSIVE.ordinal() + 1));
        }
        entityData.set(DATA_RELOAD, 0);
        fire(server, shooter);
        return true;
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id != EVENT_FIRE) {
            super.handleEntityEvent(id);
            return;
        }
        recoil = RECOIL_TICKS;
        Vec3 muzzle = muzzle(1.0f);
        Vec3 dir = barrelDirection(aimYaw(1.0f), aimPitch(1.0f));
        for (int i = 0; i < 24; i++) {
            double s = random.nextDouble() * 0.6;
            level().addAlwaysVisibleParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, muzzle.x, muzzle.y, muzzle.z,
                    dir.x * s + random.nextGaussian() * 0.05, dir.y * s + 0.03, dir.z * s + random.nextGaussian() * 0.05);
        }
        for (int i = 0; i < 10; i++) {
            level().addParticle(ParticleTypes.FLAME, muzzle.x, muzzle.y, muzzle.z,
                    dir.x * 0.5 + random.nextGaussian() * 0.08, dir.y * 0.5, dir.z * 0.5 + random.nextGaussian() * 0.08);
        }
        level().addParticle(ParticleTypes.FLASH, muzzle.x, muzzle.y, muzzle.z, 0.0, 0.0, 0.0);
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (player.isSecondaryUseActive() || isVehicle()) {
            return InteractionResult.PASS;
        }
        if (!level().isClientSide) {
            player.startRiding(this);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    protected void positionRider(Entity passenger, MoveFunction callback) {
        Vec3 back = Vec3.directionFromRotation(0.0f, entityData.get(DATA_YAW)).scale(-SEAT_BACK);
        callback.accept(passenger, getX() + back.x, getY() + 0.05, getZ() + back.z);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (isInvulnerableTo(source) || isRemoved()) {
            return false;
        }
        if (level().isClientSide) {
            return true;
        }
        if (source.getEntity() instanceof Player player && player.getAbilities().instabuild) {
            discard();
            return true;
        }
        health -= amount;
        markHurt();
        if (health <= 0.0f) {
            spawnAtLocation(WotwItems.FIELD_GUN.get());
            ((ServerLevel) level()).sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 0.8, getZ(), 12,
                    0.6, 0.4, 0.6, 0.02);
            discard();
        }
        return true;
    }

    @Override
    public boolean isPickable() {
        return !isRemoved();
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        setAim(tag.getFloat("AimYaw"), tag.getFloat("AimPitch"));
        entityData.set(DATA_AMMO, tag.getByte("Ammo"));
        entityData.set(DATA_RELOAD, tag.getInt("Reload"));
        if (tag.contains("Health")) {
            health = tag.getFloat("Health");
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putFloat("AimYaw", entityData.get(DATA_YAW));
        tag.putFloat("AimPitch", entityData.get(DATA_PITCH));
        tag.putByte("Ammo", entityData.get(DATA_AMMO));
        tag.putInt("Reload", entityData.get(DATA_RELOAD));
        tag.putFloat("Health", health);
    }
}
