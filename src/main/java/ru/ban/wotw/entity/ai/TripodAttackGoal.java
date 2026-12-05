package ru.ban.wotw.entity.ai;

import java.util.EnumSet;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import ru.ban.wotw.config.WotwConfig;
import ru.ban.wotw.entity.TripodEntity;

/**
 * Охота и атака: к цели — шагом, в досягаемости луча и при прямой видимости —
 * остановка и тепловой луч.
 */
public class TripodAttackGoal extends Goal {
    /** Стреляет с запасом, чтобы цель не выходила из луча при первом шаге. */
    private static final double ATTACK_RANGE_FACTOR = 0.8;
    private static final int REPATH_INTERVAL = 40;
    private static final int BEAM_REFRESH_TICKS = 40;

    private final TripodEntity tripod;
    private int repathCooldown;

    public TripodAttackGoal(TripodEntity tripod) {
        this.tripod = tripod;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        LivingEntity target = tripod.getTarget();
        return target != null && target.isAlive();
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
        double range = WotwConfig.HEAT_RAY_RANGE.get() * ATTACK_RANGE_FACTOR;
        boolean inRange = tripod.distanceToSqr(target) < range * range;
        if (inRange && tripod.hasLineOfSight(target)) {
            tripod.stride().stop();
            tripod.heatRay().aimAt(target, BEAM_REFRESH_TICKS);
            return;
        }
        tripod.heatRay().stop();
        if (--repathCooldown <= 0 || tripod.stride().isDone()) {
            repathCooldown = REPATH_INTERVAL;
            tripod.stride().moveTo(tripod.position(), target.position(), 1.0);
        }
    }
}
