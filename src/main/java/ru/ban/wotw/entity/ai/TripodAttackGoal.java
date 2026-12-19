package ru.ban.wotw.entity.ai;

import java.util.EnumSet;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import ru.ban.wotw.config.WotwConfig;
import ru.ban.wotw.entity.TripodEntity;
import ru.ban.wotw.weapon.TentacleGrab;

/**
 * Охота и атака: к цели — шагом, в досягаемости луча и при прямой видимости —
 * остановка и тепловой луч. Цель в досягаемости щупальца — в клетку,
 * спрятавшуюся — забрасывает чёрным дымом.
 */
public class TripodAttackGoal extends Goal {
    /** Стреляет с запасом, чтобы цель не выходила из луча при первом шаге. */
    private static final double ATTACK_RANGE_FACTOR = 0.8;
    private static final int REPATH_INTERVAL = 40;
    private static final int BEAM_REFRESH_TICKS = 40;
    /** Спрятавшуюся цель машина забрасывает чёрным дымом. */
    private static final double SMOKE_RANGE = 64.0;
    private static final int SMOKE_COOLDOWN = 160;

    private final TripodEntity tripod;
    private int repathCooldown;
    private int smokeCooldown;

    public TripodAttackGoal(TripodEntity tripod) {
        this.tripod = tripod;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        LivingEntity target = tripod.getTarget();
        if (target instanceof TripodEntity other && (other.isDowned() || other.isLifeless())) {
            // Сбитую машину не добивают: она уже не опасна
            tripod.setTarget(null);
            return false;
        }
        return target != null && target.isAlive();
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void start() {
        repathCooldown = 0;
        tripod.stride().stop();
    }

    @Override
    public void stop() {
        tripod.heatRay().stop();
        tripod.stride().stop();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        LivingEntity target = tripod.getTarget();
        if (target == null) {
            return;
        }
        if (tripod.grab().phase() != TentacleGrab.Phase.IDLE) {
            tripod.stride().stop();
            tripod.heatRay().stop();
            return;
        }
        if (tripod.grab().canGrab(target)) {
            tripod.stride().stop();
            tripod.heatRay().stop();
            tripod.grab().start(target);
            return;
        }
        double range = WotwConfig.HEAT_RAY_RANGE.get() * ATTACK_RANGE_FACTOR;
        boolean inRange = tripod.distanceToSqr(target) < range * range;
        if (inRange && tripod.hasLineOfSight(target)) {
            tripod.stride().stop();
            // По машине бьют в колпак: основной хитбокс у неё у земли между ногами
            tripod.heatRay().aimAt(target instanceof TripodEntity other ? other.hoodPart() : target,
                    BEAM_REFRESH_TICKS);
            return;
        }
        tripod.heatRay().stop();
        // Чёрный дым машинам не вредит — по машине его не тратят
        if (--smokeCooldown <= 0 && !(target instanceof TripodEntity)
                && tripod.distanceToSqr(target) < SMOKE_RANGE * SMOKE_RANGE) {
            smokeCooldown = SMOKE_COOLDOWN;
            tripod.launchSmoke(target.position());
        }
        if (--repathCooldown <= 0 || tripod.stride().isDone()) {
            repathCooldown = REPATH_INTERVAL;
            tripod.stride().moveTo(tripod.position(), target.position(), 1.0);
        }
    }
}
