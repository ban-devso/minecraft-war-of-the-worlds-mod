package ru.ban.wotw.entity.tripod;

import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Трёхтактная походка (сервер): одновременно переставляется одна нога,
 * остальные стоят. Хранит точки опоры стоп на земле.
 */
public final class TripodLegs {
    private static final int STEP_TICKS = 12;
    private static final double LEAD_TICKS = STEP_TICKS * 1.5;
    private static final double STEP_TRIGGER = 1.0;
    private static final double IDLE_TRIGGER = 2.0;
    private static final double MIN_LIFT = 2.5;
    private static final double LIFT_CLEARANCE = 1.5;
    private static final int ARC_SAMPLES = 5;
    /** Стопа, отставшая сильнее, останавливает корпус, пока не будет переставлена. */
    private static final double LAG_SLOWDOWN = 6.0;
    private static final double LAG_STOP = 9.0;
    private static final double MAX_BODY_RISE = 0.35;

    private final Vec3[] feet = new Vec3[TripodGeometry.LEGS];
    private int stepLeg = -1;
    private int stepTick;
    private Vec3 stepFrom = Vec3.ZERO;
    private Vec3 stepTo = Vec3.ZERO;
    private double stepLift;
    private int nextLeg;

    public boolean isReady() {
        return feet[0] != null;
    }

    public Vec3 foot(int leg) {
        return feet[leg];
    }

    public int steppingLeg() {
        return stepLeg;
    }

    public float stepProgress() {
        return stepLeg < 0 ? 0.0f : (float) stepTick / STEP_TICKS;
    }

    public void reset(Level level, Vec3 base, float yaw) {
        for (int i = 0; i < feet.length; i++) {
            Vec3 rest = TripodGeometry.restFoot(base, i, yaw);
            TripodTerrain.Surface surface = TripodTerrain.sample(level, rest.x, rest.z);
            feet[i] = new Vec3(rest.x, surface != null ? surface.ground() : base.y, rest.z);
        }
        stepLeg = -1;
    }

    /** Доля скорости корпуса: ноги не должны отставать и вытягиваться в струну. */
    public double speedFactor(Vec3 base, float yaw) {
        double factor = 1.0;
        for (int i = 0; i < feet.length; i++) {
            if (i == stepLeg) {
                continue;
            }
            Vec3 rest = TripodGeometry.restFoot(base, i, yaw);
            double lag = horizontalDistance(feet[i], rest);
            factor = Math.min(factor, 1.0 - Mth.clamp((lag - LAG_SLOWDOWN) / (LAG_STOP - LAG_SLOWDOWN), 0.0, 1.0));
            Vec3 hip = TripodGeometry.hip(base, i, yaw);
            Vec3 ankle = feet[i].add(0.0, TripodGeometry.ANKLE, 0.0);
            if (hip.distanceTo(ankle) > TripodGeometry.MAX_REACH) {
                factor = 0.0;
            }
        }
        return factor;
    }

    public void tick(Level level, Vec3 base, float yaw, Vec3 velocity) {
        if (stepLeg >= 0) {
            advanceStep();
            return;
        }
        boolean moving = velocity.horizontalDistanceSqr() > 1.0e-4;
        Vec3 lead = velocity.scale(LEAD_TICKS);
        int leg = pickLeg(base, yaw, lead, moving);
        if (leg >= 0) {
            startStep(level, leg, base, yaw, lead);
        }
    }

    /** Высота основания корпуса: по опорам, но так, чтобы все ноги дотягивались. */
    public double bodyBaseY(Vec3 base, float yaw) {
        double sum = 0.0;
        double maxBase = Double.MAX_VALUE;
        for (int i = 0; i < feet.length; i++) {
            Vec3 support = i == stepLeg ? stepFrom.lerp(stepTo, stepProgress()) : feet[i];
            sum += support.y;
            Vec3 hip = TripodGeometry.hip(base, i, yaw);
            double horizontal = horizontalDistance(hip, support);
            double reach = TripodGeometry.MAX_REACH;
            double vertical = Math.sqrt(Math.max(0.0, reach * reach - horizontal * horizontal));
            maxBase = Math.min(maxBase, support.y + TripodGeometry.ANKLE + vertical - TripodGeometry.HIP_HEIGHT);
        }
        double desired = Math.min(sum / feet.length, maxBase);
        return base.y + Mth.clamp(desired - base.y, -MAX_BODY_RISE, MAX_BODY_RISE);
    }

    private int pickLeg(Vec3 base, float yaw, Vec3 lead, boolean moving) {
        int worst = -1;
        double worstError = IDLE_TRIGGER;
        for (int i = 0; i < feet.length; i++) {
            Vec3 target = TripodGeometry.restFoot(base, i, yaw).add(lead);
            double error = horizontalDistance(feet[i], target);
            if (moving && i == nextLeg && error > STEP_TRIGGER) {
                return i;
            }
            if (error > worstError) {
                worst = i;
                worstError = error;
            }
        }
        return worst;
    }

    private void startStep(Level level, int leg, Vec3 base, float yaw, Vec3 lead) {
        Vec3 target = TripodGeometry.restFoot(base, leg, yaw).add(lead);
        TripodTerrain.Surface surface = TripodTerrain.sample(level, target.x, target.z);
        if (surface == null) {
            return;
        }
        stepLeg = leg;
        stepTick = 0;
        stepFrom = feet[leg];
        stepTo = new Vec3(target.x, surface.ground(), target.z);
        stepLift = liftFor(level, stepFrom, stepTo);
        nextLeg = (leg + 1) % feet.length;
    }

    private void advanceStep() {
        stepTick++;
        float t = stepProgress();
        double eased = t * t * (3.0 - 2.0 * t);
        Vec3 flat = stepFrom.lerp(stepTo, eased);
        feet[stepLeg] = flat.add(0.0, stepLift * Math.sin(Math.PI * t), 0.0);
        if (stepTick >= STEP_TICKS) {
            feet[stepLeg] = stepTo;
            stepLeg = -1;
        }
    }

    /** Дуга шага проходит над самым высоким препятствием на пути стопы. */
    private static double liftFor(Level level, Vec3 from, Vec3 to) {
        double highest = Math.max(from.y, to.y);
        for (int s = 1; s < ARC_SAMPLES; s++) {
            Vec3 p = from.lerp(to, (double) s / ARC_SAMPLES);
            TripodTerrain.Surface surface = TripodTerrain.sample(level, p.x, p.z);
            if (surface != null) {
                highest = Math.max(highest, surface.ground());
            }
        }
        double middle = (from.y + to.y) * 0.5;
        return Math.max(MIN_LIFT, highest + LIFT_CLEARANCE - middle);
    }

    private static double horizontalDistance(Vec3 a, Vec3 b) {
        double dx = a.x - b.x;
        double dz = a.z - b.z;
        return Math.sqrt(dx * dx + dz * dz);
    }
}
