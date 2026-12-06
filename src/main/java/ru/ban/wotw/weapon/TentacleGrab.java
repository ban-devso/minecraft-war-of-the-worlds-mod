package ru.ban.wotw.weapon;

import java.util.List;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import ru.ban.wotw.config.WotwConfig;
import ru.ban.wotw.entity.TripodEntity;
import ru.ban.wotw.entity.tripod.TripodGeometry;

/**
 * Захват щупальцем (сервер): щупальце тянется к жертве, поднимает её в клетку,
 * втягивается. Пленники — пассажиры триножника. Удар по щупальцу во время
 * захвата заставляет отпустить; игрок вырывается частыми прыжками.
 */
public final class TentacleGrab {
    public enum Phase {
        IDLE, REACH, LIFT, RETRACT
    }

    /** Щупальце тянется, пока машина приседает. */
    private static final int REACH_TICKS = 20;
    private static final int RETRACT_TICKS = 12;
    /** Жертва успела отбежать дальше досягаемости — щупальце сдаётся. */
    private static final double ESCAPE_MARGIN = 2.0;
    private static final int COOLDOWN_TICKS = 60;
    private static final int ESCAPE_PRESSES = 12;
    private static final int ESCAPE_WINDOW_TICKS = 60;
    private static final int HINT_INTERVAL = 10;
    public static final String KEY_STRUGGLE = "message.wotw.cage.struggle";

    private final TripodEntity owner;
    private final Map<UUID, Struggle> struggles = new HashMap<>();
    private Phase phase = Phase.IDLE;
    private int ticks;
    private int tentacle;
    private int cooldown;
    private LivingEntity victim;
    private Vec3 tip = Vec3.ZERO;
    private Vec3 liftStart = Vec3.ZERO;
    private Entity releasing;
    private static final int RELEASE_SLOW_FALL_TICKS = 200;

    /** Счётчик нажатий прыжка: фронты нажатия за скользящее окно. */
    private static final class Struggle {
        boolean wasJumping;
        int presses;
        int windowStart;
    }

    public TentacleGrab(TripodEntity owner) {
        this.owner = owner;
    }

    public Phase phase() {
        return phase;
    }

    public int tentacle() {
        return tentacle;
    }

    public Vec3 tip() {
        return tip;
    }

    public Vec3 liftStart() {
        return liftStart;
    }

    public LivingEntity victim() {
        return victim;
    }

    public float progress() {
        return switch (phase) {
            case REACH -> (float) ticks / REACH_TICKS;
            case LIFT -> (float) ticks / WotwConfig.TENTACLE_LIFT_TICKS.get();
            case RETRACT -> (float) ticks / RETRACT_TICKS;
            case IDLE -> 0.0f;
        };
    }

    /** Разрешён ли сейчас выход этого пассажира (вырвался или отпущен). */
    public boolean isReleasing(Entity passenger) {
        return passenger == releasing;
    }

    public boolean canGrab(LivingEntity target) {
        if (phase != Phase.IDLE || cooldown > 0 || target.isPassenger() || target instanceof TripodEntity
                || target.getTags().contains(TripodEntity.FED_TAG) || isUntouchable(target)) {
            return false;
        }
        if (owner.cageCount() >= WotwConfig.CAGE_CAPACITY.get()) {
            return false;
        }
        // Дотянется ли присевшая машина: по горизонтали — tentacleRange, по прямой — длина с вытягиванием
        Vec3 root = root(nearestTentacle(target.position())).subtract(0.0, TripodGeometry.CROUCH_DEPTH, 0.0);
        Vec3 center = target.getBoundingBox().getCenter();
        double range = WotwConfig.TENTACLE_RANGE.get();
        double reach = TripodGeometry.TENTACLE_LENGTH * TripodGeometry.TENTACLE_MAX_STRETCH;
        double dx = center.x - root.x;
        double dz = center.z - root.z;
        return dx * dx + dz * dz < range * range && root.distanceToSqr(center) < reach * reach;
    }

    /** Творческий режим и наблюдатель машину не интересуют, как и обычных мобов. */
    public static boolean isUntouchable(Entity entity) {
        return entity instanceof Player player && (player.isCreative() || player.isSpectator());
    }

    /** Машина приседает, пока щупальце тянется и поднимает добычу. */
    public boolean isReaching() {
        return phase == Phase.REACH || phase == Phase.LIFT;
    }

    public void start(LivingEntity target) {
        victim = target;
        tentacle = nearestTentacle(target.position());
        tip = root(tentacle);
        setPhase(Phase.REACH);
        owner.playSound(SoundEvents.CHAIN_PLACE, 3.0f, 0.5f);
    }

    public void tick(ServerLevel level) {
        if (cooldown > 0) {
            cooldown--;
        }
        tickStruggles();
        if (phase == Phase.IDLE) {
            return;
        }
        ticks++;
        Vec3 root = root(tentacle);
        switch (phase) {
            case REACH -> {
                double reach = TripodGeometry.TENTACLE_LENGTH * TripodGeometry.TENTACLE_MAX_STRETCH + ESCAPE_MARGIN;
                if (victim == null || !victim.isAlive() || victim.isPassenger()
                        || root.distanceTo(victim.getBoundingBox().getCenter()) > reach + TripodGeometry.CROUCH_DEPTH) {
                    setPhase(Phase.RETRACT);
                    return;
                }
                tip = root.lerp(victim.getBoundingBox().getCenter(), Math.min(1.0, progress()));
                if (ticks >= REACH_TICKS) {
                    liftStart = victim.position();
                    if (victim.startRiding(owner, true)) {
                        level.playSound(null, victim.blockPosition(), SoundEvents.CHAIN_HIT, SoundSource.HOSTILE,
                                2.0f, 0.6f);
                        setPhase(Phase.LIFT);
                    } else {
                        setPhase(Phase.RETRACT);
                    }
                }
            }
            case LIFT -> {
                if (victim == null || victim.getVehicle() != owner) {
                    setPhase(Phase.RETRACT);
                    return;
                }
                tip = victim.position();
                if (ticks >= WotwConfig.TENTACLE_LIFT_TICKS.get()) {
                    setPhase(Phase.RETRACT);
                }
            }
            case RETRACT -> {
                tip = tip.lerp(root, Math.min(1.0, progress()));
                if (ticks >= RETRACT_TICKS) {
                    victim = null;
                    setPhase(Phase.IDLE);
                }
            }
            case IDLE -> {
            }
        }
    }

    /** Удар по щупальцу: отпускает поднимаемую жертву и втягивается. */
    public void onTentacleHit() {
        if (phase == Phase.LIFT && victim != null) {
            drop(victim);
        }
        if (phase == Phase.REACH || phase == Phase.LIFT) {
            cooldown = COOLDOWN_TICKS;
            setPhase(Phase.RETRACT);
        }
    }

    /** Сбитая машина: клетка разбита, все пленники на свободе, щупальце замирает. */
    public void freeAll() {
        releasePrisoners();
        setPhase(Phase.IDLE);
    }

    /** Выпускает всех пленников (не пилота); они медленно спускаются на землю. */
    public void releasePrisoners() {
        for (Entity passenger : List.copyOf(owner.getPassengers())) {
            if (owner.isPilot(passenger)) {
                continue;
            }
            drop(passenger);
            if (passenger instanceof LivingEntity living) {
                living.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, RELEASE_SLOW_FALL_TICKS));
            }
        }
    }

    /** Место пленника: подъём от точки захвата или сиденье клетки. */
    public Vec3 passengerPosition(Entity passenger, int seat, float liftProgress, Vec3 start) {
        Vec3 seatPos = TripodGeometry.modelPoint(owner.position(),
                TripodGeometry.CAGE_SEATS_PX.get(Math.min(seat, TripodGeometry.CAGE_SEATS_PX.size() - 1)),
                owner.yHeadRot);
        if (liftProgress < 1.0f) {
            float t = liftProgress * liftProgress * (3 - 2 * liftProgress);
            return start.lerp(seatPos, t);
        }
        return seatPos;
    }

    private void tickStruggles() {
        for (Entity passenger : owner.getPassengers()) {
            if (!(passenger instanceof Player player) || owner.isPilot(player)) {
                continue;
            }
            Struggle s = struggles.computeIfAbsent(player.getUUID(), id -> new Struggle());
            if (owner.tickCount - s.windowStart > ESCAPE_WINDOW_TICKS) {
                s.windowStart = owner.tickCount;
                s.presses = 0;
            }
            if (player.jumping && !s.wasJumping) {
                s.presses++;
            }
            s.wasJumping = player.jumping;
            if (owner.tickCount % HINT_INTERVAL == 0 || player.jumping) {
                player.displayClientMessage(Component.translatable(KEY_STRUGGLE, s.presses, ESCAPE_PRESSES), true);
            }
            if (s.presses >= ESCAPE_PRESSES) {
                struggles.remove(player.getUUID());
                drop(player);
                if (player == victim) {
                    setPhase(Phase.RETRACT);
                }
                return;
            }
        }
        struggles.keySet().removeIf(id -> owner.getPassengers().stream().noneMatch(p -> p.getUUID().equals(id)));
    }

    /** Отпустить пассажира: выход разрешён, падение с нуля. */
    public void drop(Entity passenger) {
        releasing = passenger;
        passenger.stopRiding();
        releasing = null;
        passenger.resetFallDistance();
    }

    private void setPhase(Phase next) {
        phase = next;
        ticks = 0;
    }

    /** Корень щупальца в мире. */
    public Vec3 root(int index) {
        return TripodGeometry.modelPoint(owner.position(), TripodGeometry.TENTACLE_ROOTS_PX.get(index), owner.yBodyRot);
    }

    private int nearestTentacle(Vec3 target) {
        int best = 0;
        double bestDistance = Double.MAX_VALUE;
        for (int i = 0; i < TripodGeometry.TENTACLE_ROOTS_PX.size(); i++) {
            double d = root(i).distanceToSqr(target);
            if (d < bestDistance) {
                bestDistance = d;
                best = i;
            }
        }
        return best;
    }
}
