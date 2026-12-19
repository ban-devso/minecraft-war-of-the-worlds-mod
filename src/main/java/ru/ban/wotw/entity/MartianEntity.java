package ru.ban.wotw.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import ru.ban.wotw.config.WotwConfig;

/**
 * Марсианин по роману: огромная голова-туша на шестнадцати щупальцах, держится у своего
 * цилиндра и собирает машину. Сам не нападает, подошедших разглядывает; раненый уползает.
 * Не исчезает вдали от игрока: его гибель срывает вторжение.
 */
public class MartianEntity extends PathfinderMob {
    /** Глаза под складками туши, ниже её макушки. */
    private static final float EYE_HEIGHT = 1.05f;
    private static final int HOME_RADIUS = 7;
    private static final long TICKS_PER_DAY = 24000L;
    private static final int SICK_INTERVAL = 40;
    private static final float SICK_DAMAGE = 3.0f;
    /** Щупальца раскинуты на 2,5–3 блока от туши: рамка отсечения рендера шире хитбокса. */
    private static final double TENTACLE_REACH = 2.8;

    private long bornAt = Long.MIN_VALUE;

    public MartianEntity(EntityType<? extends MartianEntity> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    @Override
    public boolean removeWhenFarAway(double distanceSqr) {
        return false;
    }

    @Override
    protected float getStandingEyeHeight(Pose pose, EntityDimensions dimensions) {
        return EYE_HEIGHT;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 24.0)
                .add(Attributes.MOVEMENT_SPEED, 0.2)
                .add(Attributes.FOLLOW_RANGE, 16.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.6);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new PanicGoal(this, 1.6));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8));
        goalSelector.addGoal(4, new LookAtPlayerGoal(this, Player.class, 10.0f, 0.6f));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide) {
            return;
        }
        long now = level().getGameTime();
        if (bornAt == Long.MIN_VALUE) {
            bornAt = now;
        }
        // Земные микробы: через microbeDays дней марсианин чахнет и умирает
        if (now - bornAt >= WotwConfig.MICROBE_DAYS.get() * TICKS_PER_DAY && tickCount % SICK_INTERVAL == 0) {
            hurt(damageSources().wither(), SICK_DAMAGE);
        }
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(TENTACLE_REACH, 0.2, TENTACLE_REACH);
    }

    /** Отладка: состарить на ticks тиков. */
    public void age(long ticks) {
        bornAt = (bornAt == Long.MIN_VALUE ? level().getGameTime() : bornAt) - ticks;
    }

    /** Марсиане не уползают от своей ямы дальше нескольких блоков. */
    public void setHome(BlockPos home) {
        restrictTo(home, HOME_RADIUS);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.ALLAY_AMBIENT_WITHOUT_ITEM;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.ALLAY_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.ALLAY_DEATH;
    }

    @Override
    public float getVoicePitch() {
        return 0.55f + random.nextFloat() * 0.15f;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putLong("BornAt", bornAt);
        if (hasRestriction()) {
            tag.put("Home", NbtUtils.writeBlockPos(getRestrictCenter()));
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Home", Tag.TAG_COMPOUND)) {
            setHome(NbtUtils.readBlockPos(tag.getCompound("Home")));
        }
        if (tag.contains("BornAt")) {
            bornAt = tag.getLong("BornAt");
        }
    }
}
