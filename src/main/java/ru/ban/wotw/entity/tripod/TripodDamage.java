package ru.ban.wotw.entity.tripod;

import java.util.Arrays;

import net.minecraft.nbt.CompoundTag;

/**
 * Прочность ног. Попадания по корпусу и колпаку идут в здоровье сущности,
 * по ногам — сюда. Одна подбитая нога — машина хромает, две — падает.
 */
public final class TripodDamage {
    public static final float LEG_MAX_HEALTH = 150.0f;
    private static final String TAG_LEGS = "LegHealth";

    public enum Zone {
        HOOD(3.0f, false),
        /** Удар по щупальцу не ранит машину, а заставляет отпустить добычу. */
        TENTACLE(0.0f, false),
        BODY(1.0f, false),
        HIP(0.5f, true),
        KNEE(1.5f, true),
        SHIN(0.5f, true);

        private final float multiplier;
        private final boolean leg;

        Zone(float multiplier, boolean leg) {
            this.multiplier = multiplier;
            this.leg = leg;
        }

        public float multiplier() {
            return multiplier;
        }

        public boolean isLeg() {
            return leg;
        }
    }

    private final float[] legHealth = new float[TripodGeometry.LEGS];

    public TripodDamage() {
        Arrays.fill(legHealth, LEG_MAX_HEALTH);
    }

    public float legHealth(int leg) {
        return legHealth[leg];
    }

    public boolean isBroken(int leg) {
        return legHealth[leg] <= 0.0f;
    }

    public int brokenCount() {
        int count = 0;
        for (float health : legHealth) {
            if (health <= 0.0f) {
                count++;
            }
        }
        return count;
    }

    public void repairLeg(int leg) {
        legHealth[leg] = LEG_MAX_HEALTH;
    }

    public void damageLeg(int leg, float amount) {
        legHealth[leg] = Math.max(0.0f, legHealth[leg] - amount);
    }

    public void save(CompoundTag tag) {
        int[] bits = new int[legHealth.length];
        for (int i = 0; i < bits.length; i++) {
            bits[i] = Float.floatToIntBits(legHealth[i]);
        }
        tag.putIntArray(TAG_LEGS, bits);
    }

    public void load(CompoundTag tag) {
        int[] bits = tag.getIntArray(TAG_LEGS);
        for (int i = 0; i < Math.min(bits.length, legHealth.length); i++) {
            legHealth[i] = Float.intBitsToFloat(bits[i]);
        }
    }
}
