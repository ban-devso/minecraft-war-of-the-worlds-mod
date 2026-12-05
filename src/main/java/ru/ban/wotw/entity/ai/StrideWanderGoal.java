package ru.ban.wotw.entity.ai;

import java.util.EnumSet;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;
import ru.ban.wotw.entity.TripodEntity;

/** Патрульное блуждание: точка в 24–56 блоках, при застревании — новая. */
public class StrideWanderGoal extends Goal {
    private static final int START_CHANCE = 60;
    private static final double MIN_DISTANCE = 24.0;
    private static final double MAX_DISTANCE = 56.0;
    private static final int STUCK_CHECK_TICKS = 100;
    private static final double STUCK_DISTANCE = 1.5;

    private final TripodEntity tripod;
    private Vec3 lastCheck = Vec3.ZERO;
    private int ticksSinceCheck;

    public StrideWanderGoal(TripodEntity tripod) {
        this.tripod = tripod;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        return tripod.stride().isDone() && tripod.heatRay().aim() == null
                && tripod.getRandom().nextInt(START_CHANCE) == 0;
    }

    @Override
    public boolean canContinueToUse() {
        return !tripod.stride().isDone();
    }

    @Override
    public void start() {
        float angle = tripod.getRandom().nextFloat() * Mth.TWO_PI;
        double distance = Mth.lerp(tripod.getRandom().nextDouble(), MIN_DISTANCE, MAX_DISTANCE);
        Vec3 target = tripod.position().add(Mth.cos(angle) * distance, 0.0, Mth.sin(angle) * distance);
        tripod.stride().moveTo(tripod.position(), target, 1.0);
        lastCheck = tripod.position();
        ticksSinceCheck = 0;
    }

    @Override
    public void tick() {
        if (++ticksSinceCheck < STUCK_CHECK_TICKS) {
            return;
        }
        if (tripod.position().distanceTo(lastCheck) < STUCK_DISTANCE) {
            tripod.stride().stop();
        }
        lastCheck = tripod.position();
        ticksSinceCheck = 0;
    }

    @Override
    public void stop() {
        tripod.stride().stop();
    }
}
