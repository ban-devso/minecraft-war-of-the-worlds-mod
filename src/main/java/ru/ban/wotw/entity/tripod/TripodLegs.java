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
    private static final double BROKEN_LIFT = 0.6;
    private static final double LIFT_CLEARANCE = 1.5;
    private static final int ARC_SAMPLES = 5;
    /** Стопа, отставшая сильнее, останавливает корпус, пока не будет переставлена. */
    private static final double LAG_SLOWDOWN = 6.0;
    private static final double LAG_STOP = 9.0;
    private static final double MAX_BODY_RISE = 0.35;
    /** Доля разницы высот, которую корпус выбирает за тик: подъём плавный, без подпрыгиваний. */
    private static final double BODY_FOLLOW = 0.12;
    /**
     * Стойка ниже предельной: колени согнуты, и ноге есть куда тянуться на ходу.
     * Без неё нога в покое выпрямлена на 90 % и корпус идёт рывками «стоп — бросок».
     */
    public static final double STANCE_DROP = 2.0;
    /** Стопа сначала отрывается, потом идёт вперёд и в конце опускается почти отвесно. */
    private static final double SWING_START = 0.12;
    private static final double SWING_END = 0.88;
    /** Низ корпуса держится над рельефом под ним хотя бы на столько блоков. */
    private static final double BODY_CLEARANCE = 1.5;
    /** Корпус держит ноги чуть короче предела, иначе проверка растяжения дрожит на границе. */
    private static final double BODY_REACH_MARGIN = 0.97;
    private static final double STRETCH_SLOWDOWN = 0.95;
    private static final int FOOT_CANDIDATES = 21;
    private static final double FOOT_SEARCH_STEP = 0.75;
    private static final double MIN_FOOT_RADIUS = 0.4;
    private static final double UNREACHABLE_PENALTY = 1000.0;

    private final Vec3[] feet = new Vec3[TripodGeometry.LEGS];
    private int stepLeg = -1;
    private int stepTick;
    private Vec3 stepFrom = Vec3.ZERO;
    private Vec3 stepTo = Vec3.ZERO;
    private double stepLift;
    private int stepTicks = STEP_TICKS;
    private int nextLeg;
    /** Подбитые ноги волочатся: шаг вдвое дольше и почти без подъёма. */
    private final boolean[] broken = new boolean[TripodGeometry.LEGS];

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
        return stepLeg < 0 ? 0.0f : (float) stepTick / stepTicks;
    }

    public void setBroken(int leg, boolean value) {
        broken[leg] = value;
    }

    public void reset(Level level, Vec3 base, float yaw) {
        for (int i = 0; i < feet.length; i++) {
            Vec3 rest = TripodGeometry.restFoot(base, i, yaw);
            TripodTerrain.Surface surface = TripodTerrain.sample(level, rest.x, rest.z, reachCeiling(base));
            feet[i] = new Vec3(rest.x, surface != null ? surface.ground() : base.y, rest.z);
        }
        stepLeg = -1;
    }

    /**
     * Доля скорости корпуса: стопа не должна отставать назад по ходу движения
     * и вытягиваться в струну. Сдвиг стопы вдоль луча ноги отставанием не считается.
     */
    public double speedFactor(Vec3 base, float yaw) {
        Vec3 forward = TripodGeometry.forward(yaw);
        double factor = 1.0;
        for (int i = 0; i < feet.length; i++) {
            if (i == stepLeg) {
                continue;
            }
            Vec3 rest = TripodGeometry.restFoot(base, i, yaw);
            double lag = -((feet[i].x - rest.x) * forward.x + (feet[i].z - rest.z) * forward.z);
            factor = Math.min(factor, 1.0 - Mth.clamp((lag - LAG_SLOWDOWN) / (LAG_STOP - LAG_SLOWDOWN), 0.0, 1.0));
            double stretch = reachRatio(base, i, yaw);
            factor = Math.min(factor, 1.0 - Mth.clamp((stretch - STRETCH_SLOWDOWN) / (1.0 - STRETCH_SLOWDOWN), 0.0, 1.0));
        }
        return factor;
    }

    /** Наибольшее отношение длины бедро–лодыжка к пределу ноги; для отладки. */
    public double maxStretch(Vec3 base, float yaw) {
        double max = 0.0;
        for (int i = 0; i < feet.length; i++) {
            Vec3 hip = TripodGeometry.hip(base, i, yaw);
            double length = hip.distanceTo(feet[i].add(0.0, TripodGeometry.ANKLE, 0.0));
            max = Math.max(max, length / (TripodGeometry.THIGH + TripodGeometry.SHIN));
        }
        return max;
    }

    private boolean overstretched(Vec3 base, int leg, float yaw) {
        return reachRatio(base, leg, yaw) > 1.0;
    }

    /** Длина бедро–лодыжка относительно предела ноги {@link TripodGeometry#MAX_REACH}. */
    private double reachRatio(Vec3 base, int leg, float yaw) {
        Vec3 hip = TripodGeometry.hip(base, leg, yaw);
        return hip.distanceTo(feet[leg].add(0.0, TripodGeometry.ANKLE, 0.0)) / TripodGeometry.MAX_REACH;
    }

    public void tick(Level level, Vec3 base, float yaw, Vec3 velocity) {
        if (stepLeg >= 0) {
            advanceStep();
            return;
        }
        boolean moving = velocity.horizontalDistanceSqr() > 1.0e-4;
        Vec3 lead = velocity.scale(LEAD_TICKS);
        Vec3[] targets = new Vec3[feet.length];
        for (int i = 0; i < feet.length; i++) {
            targets[i] = footTarget(level, i, base, yaw, lead);
        }
        int leg = pickLeg(base, yaw, targets, moving);
        if (leg >= 0) {
            startStep(level, leg, targets[leg]);
        }
    }

    /**
     * Высота основания корпуса: по опорам, не ниже рельефа под корпусом и так,
     * чтобы все ноги дотягивались.
     */
    public double bodyBaseY(Level level, Vec3 base, float yaw, double crouch) {
        double sum = 0.0;
        double maxBase = Double.MAX_VALUE;
        for (int i = 0; i < feet.length; i++) {
            Vec3 support = i == stepLeg ? stepFrom.lerp(stepTo, stepProgress()) : feet[i];
            sum += support.y;
            Vec3 hip = TripodGeometry.hip(base, i, yaw);
            double horizontal = horizontalDistance(hip, support);
            double reach = TripodGeometry.MAX_REACH * BODY_REACH_MARGIN;
            double vertical = Math.sqrt(Math.max(0.0, reach * reach - horizontal * horizontal));
            maxBase = Math.min(maxBase, support.y + TripodGeometry.ANKLE + vertical - TripodGeometry.HIP_HEIGHT);
        }
        double desired = sum / feet.length - crouch - STANCE_DROP;
        TripodTerrain.Surface under = TripodTerrain.sample(level, base.x, base.z);
        if (under != null) {
            desired = Math.max(desired, under.ground() + BODY_CLEARANCE - TripodGeometry.BODY_BOTTOM - crouch);
        }
        // Если зазор и длина ног спорят (навес, тонкая площадка), побеждают ноги:
        // корпус пройдёт сквозь навес, но машина не повиснет без опоры
        desired = Math.min(desired, maxBase);
        double delta = desired - base.y;
        // Вниз — сразу, сколько требуют ноги; вверх — с запаздыванием, как тяжёлый корпус
        double next = base.y + (delta < 0.0 && base.y > maxBase ? delta : delta * BODY_FOLLOW);
        return base.y + Mth.clamp(next - base.y, -MAX_BODY_RISE, MAX_BODY_RISE);
    }

    /** Ошибка ноги считается от выбранной точки опоры, а не от штатной. */
    private int pickLeg(Vec3 base, float yaw, Vec3[] targets, boolean moving) {
        for (int i = 0; i < feet.length; i++) {
            int leg = (nextLeg + i) % feet.length;
            if (targets[leg] != null && overstretched(base, leg, yaw)) {
                return leg;
            }
        }
        int worst = -1;
        double worstError = IDLE_TRIGGER;
        for (int i = 0; i < feet.length; i++) {
            if (targets[i] == null) {
                continue;
            }
            double error = horizontalDistance(feet[i], targets[i]);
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

    private void startStep(Level level, int leg, Vec3 target) {
        stepLeg = leg;
        stepTick = 0;
        stepFrom = feet[leg];
        stepTo = target;
        stepLift = broken[leg] ? BROKEN_LIFT : liftFor(level, stepFrom, stepTo);
        stepTicks = broken[leg] ? STEP_TICKS * 2 : STEP_TICKS;
        nextLeg = (leg + 1) % feet.length;
    }

    /**
     * Точка опоры на луче ноги. Штатная — на радиусе покоя; если туда не
     * достать (обрыв, яма), берётся ближайшая достижимая, иначе наименее растянутая.
     */
    private static Vec3 footTarget(Level level, int leg, Vec3 base, float yaw, Vec3 lead) {
        Vec3 dir = TripodGeometry.legDirection(leg, yaw);
        Vec3 hip = TripodGeometry.hip(base, leg, yaw);
        Vec3 best = null;
        double bestScore = Double.MAX_VALUE;
        for (int i = 0; i < FOOT_CANDIDATES; i++) {
            double offset = FOOT_SEARCH_STEP * ((i + 1) / 2) * (i % 2 == 0 ? 1 : -1);
            double radius = TripodGeometry.REST_FOOT_RADIUS + offset;
            if (radius < TripodGeometry.REST_FOOT_RADIUS * MIN_FOOT_RADIUS) {
                continue;
            }
            double x = base.x + dir.x * radius + lead.x;
            double z = base.z + dir.z * radius + lead.z;
            TripodTerrain.Surface surface = TripodTerrain.sample(level, x, z, hip.y + TripodGeometry.MAX_REACH);
            if (surface == null) {
                continue;
            }
            Vec3 candidate = new Vec3(x, surface.ground(), z);
            double stretch = hip.distanceTo(candidate.add(0.0, TripodGeometry.ANKLE, 0.0)) / TripodGeometry.MAX_REACH;
            double score = stretch <= 1.0 ? Math.abs(offset) : UNREACHABLE_PENALTY + stretch;
            if (score < bestScore) {
                best = candidate;
                bestScore = score;
            }
        }
        return best;
    }

    private void advanceStep() {
        stepTick++;
        float t = stepProgress();
        double swing = Mth.clamp((t - SWING_START) / (SWING_END - SWING_START), 0.0, 1.0);
        double eased = swing * swing * (3.0 - 2.0 * swing);
        Vec3 flat = stepFrom.lerp(stepTo, eased);
        feet[stepLeg] = flat.add(0.0, stepLift * Math.pow(Math.sin(Math.PI * t), 0.7), 0.0);
        if (stepTick >= stepTicks) {
            feet[stepLeg] = stepTo;
            stepLeg = -1;
        }
    }

    /** Дуга шага проходит над самым высоким препятствием на пути стопы. */
    private static double liftFor(Level level, Vec3 from, Vec3 to) {
        double highest = Math.max(from.y, to.y);
        for (int s = 1; s < ARC_SAMPLES; s++) {
            Vec3 p = from.lerp(to, (double) s / ARC_SAMPLES);
            // Над висящей площадкой стопу не задираем: шагаем по земле под ней
            TripodTerrain.Surface surface = TripodTerrain.sample(level, p.x, p.z,
                    Math.max(from.y, to.y) + TripodGeometry.MAX_REACH);
            if (surface != null) {
                highest = Math.max(highest, surface.ground());
            }
        }
        double middle = (from.y + to.y) * 0.5;
        return Math.max(MIN_LIFT, highest + LIFT_CLEARANCE - middle);
    }

    /** Выше этого стопа не встанет: бедро плюс полная длина ноги. */
    private static double reachCeiling(Vec3 base) {
        return base.y + TripodGeometry.HIP_HEIGHT + TripodGeometry.MAX_REACH;
    }

    private static double horizontalDistance(Vec3 a, Vec3 b) {
        double dx = a.x - b.x;
        double dz = a.z - b.z;
        return Math.sqrt(dx * dx + dz * dz);
    }
}
