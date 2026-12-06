package ru.ban.wotw.weapon;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import ru.ban.wotw.config.WotwConfig;
import ru.ban.wotw.entity.TripodEntity;
import ru.ban.wotw.entity.tripod.TripodGeometry;
import ru.ban.wotw.world.BlockEditBudget;

/**
 * Хватающее щупальце под ручным управлением пилота (сервер). Ползает, как камера, пилот
 * смотрит с кончика. ЛКМ рядом с существом — схватить (оно висит под кончиком), ЛКМ ещё
 * раз — отпустить: летит со скоростью кончика и размаха мышью, с высоты разбивается.
 * R — отнести пойманного в клетку. ЛКМ с зажатием по блоку — выломать его (время по
 * прочности, неразрушимые — нет); правка мира через бюджет и mobGriefing.
 */
public final class ArmTentacle extends TentacleTip {
    private static final double SPEED = 0.42;
    private static final double CLIMB = 0.25;
    private static final double MIN_HEIGHT = 0.5;
    private static final double MAX_HEIGHT = 12.0;
    private static final double HALF = 0.35;
    private static final double GRAB_RADIUS = 1.3;
    private static final double BREAK_REACH = 3.5;
    private static final float BREAK_BASE_TICKS = 4.0f;
    private static final float BREAK_TICKS_PER_HARDNESS = 6.0f;
    private static final int DELIVER_TICKS = 36;
    private static final int RETURN_TICKS = 28;
    private static final double TIP_GAIN = 2.2;
    /** Плечо размаха: поворот взгляда за тик переводится в скорость броска. */
    private static final double SWING_LEVER = 12.0;
    /** Инерция кончика и размаха: щелчок чуть позже движения ещё бросает. */
    private static final double MOMENTUM_KEEP = 0.8;
    /** Под машиной кончик идёт не выше этого над полом, потом отвесно вверх к клетке. */
    private static final double UNDER_HEIGHT = 2.5;
    private static final float UNDER_SHARE = 0.45f;
    private static final double MAX_THROW = 2.5;
    /** Насколько ниже кончика макушка пойманного. */
    public static final double HANG_DROP = HALF + 0.1;

    private LivingEntity held;
    private Vec3 previous = Vec3.ZERO;
    private Vec3 tipVelocity = Vec3.ZERO;
    private Vec3 previousLook;
    private Vec3 swing = Vec3.ZERO;
    private BlockPos breaking;
    private float breakProgress;
    private int delivering;
    private int returning;
    private Vec3 deliverFrom = Vec3.ZERO;
    private Vec3 under = Vec3.ZERO;
    private Vec3 cageTop = Vec3.ZERO;

    public ArmTentacle(TripodEntity owner) {
        super(owner);
    }

    @Override
    protected Vec3 rootPx() {
        return TripodGeometry.TENTACLE_ROOTS_PX.get(TripodGeometry.ARM_TENTACLE);
    }

    @Override
    protected float rootYaw() {
        return owner.yBodyRot;
    }

    @Override
    protected double speed() {
        return SPEED;
    }

    @Override
    protected double climb() {
        return CLIMB;
    }

    @Override
    protected double minHeight() {
        return MIN_HEIGHT;
    }

    @Override
    protected double maxHeight() {
        return MAX_HEIGHT;
    }

    @Override
    protected double half() {
        return HALF;
    }

    /** Пойманный висит под кончиком и тоже должен проходить в проёмы. */
    @Override
    protected AABB collisionBox(Vec3 at) {
        AABB tip = super.collisionBox(at);
        if (held == null) {
            return tip;
        }
        return tip.minmax(held.getDimensions(held.getPose()).makeBoundingBox(hangPoint(at)));
    }

    public LivingEntity held() {
        return held;
    }

    public float breakProgress() {
        return breaking == null ? 0.0f : breakProgress;
    }

    public boolean isDelivering() {
        return delivering > 0 || returning > 0;
    }

    /** Где стоит ногами тот, кто висит под кончиком в точке at. */
    public Vec3 hangPoint(Vec3 at) {
        double h = held == null ? 0.0 : held.getBbHeight();
        return at.subtract(0.0, HANG_DROP + h, 0.0);
    }

    @Override
    public void retract() {
        letGo(Vec3.ZERO);
        delivering = 0;
        returning = 0;
        super.retract();
    }

    @Override
    public void stow(ServerLevel level) {
        letGo(Vec3.ZERO);
        stopBreaking(level);
        delivering = 0;
        returning = 0;
        super.stow(level);
    }

    /**
     * Ввод пилота за тик. fire — ЛКМ зажата, firePressed — нажата в этот тик,
     * stowPressed — R (в клетку).
     */
    public void tick(ServerLevel level, Player pilot, float forward, float strafe, boolean rise, boolean sink,
                     float lookYaw, float lookPitch, boolean fire, boolean firePressed, boolean stowPressed) {
        if (held != null && (!held.isAlive() || held.getVehicle() != owner)) {
            held = null;
        }
        if (state == State.STOWED) {
            return;
        }
        if (delivering > 0 || returning > 0) {
            yaw = lookYaw;
            pitch = lookPitch;
            deliver(level);
        } else {
            step(level, forward, strafe, rise, sink, lookYaw, lookPitch);
        }
        trackMotion();
        if (state != State.ACTIVE || isDelivering()) {
            stopBreaking(level);
            return;
        }
        boolean grabbed = false;
        if (firePressed) {
            if (held != null) {
                letGo(throwVelocity());
                grabbed = true;
            } else {
                grabbed = tryGrab(level, pilot);
            }
        }
        if (fire && held == null && !grabbed) {
            breakTick(level);
        } else {
            stopBreaking(level);
        }
        if (stowPressed && held != null && owner.cageCount() < WotwConfig.CAGE_CAPACITY.get()) {
            deliverFrom = pos;
            planDelivery(level);
            delivering = DELIVER_TICKS;
            owner.playSound(SoundEvents.CHAIN_PLACE, 2.0f, 0.6f);
        }
    }

    /** Скорость кончика и размах взгляда за последние тики: из них складывается бросок. */
    private void trackMotion() {
        Vec3 moved = pos.subtract(previous);
        previous = pos;
        tipVelocity = tipVelocity.scale(MOMENTUM_KEEP).add(moved.scale(1.0 - MOMENTUM_KEEP));
        Vec3 look = lookVector();
        Vec3 turn = previousLook == null ? Vec3.ZERO : look.subtract(previousLook);
        previousLook = look;
        swing = swing.scale(MOMENTUM_KEEP).add(turn.scale(1.0 - MOMENTUM_KEEP));
    }

    private Vec3 throwVelocity() {
        Vec3 v = tipVelocity.scale(TIP_GAIN).add(swing.scale(SWING_LEVER));
        if (v.length() > MAX_THROW) {
            v = v.normalize().scale(MAX_THROW);
        }
        return v.lengthSqr() > 0.25 ? v.add(0.0, 0.15, 0.0) : v;
    }

    private boolean tryGrab(ServerLevel level, Player pilot) {
        AABB area = new AABB(pos, pos).inflate(GRAB_RADIUS);
        LivingEntity best = null;
        double bestDistance = Double.MAX_VALUE;
        for (LivingEntity candidate : level.getEntitiesOfClass(LivingEntity.class, area,
                e -> e.isAlive() && e != pilot && !e.isPassenger() && !(e instanceof TripodEntity)
                        && !TentacleGrab.isUntouchable(e))) {
            double d = candidate.getBoundingBox().distanceToSqr(pos);
            if (d < bestDistance) {
                best = candidate;
                bestDistance = d;
            }
        }
        if (best == null || !best.startRiding(owner, true)) {
            return false;
        }
        held = best;
        level.playSound(null, best.blockPosition(), SoundEvents.CHAIN_HIT, SoundSource.HOSTILE, 2.0f, 0.6f);
        return true;
    }

    /** Отпустить пойманного: летит с заданной скоростью, падение считается заново. */
    private void letGo(Vec3 velocity) {
        if (held == null) {
            return;
        }
        LivingEntity entity = held;
        held = null;
        owner.grab().drop(entity);
        Vec3 feet = hangPoint(pos);
        entity.teleportTo(feet.x, feet.y, feet.z);
        entity.setDeltaMovement(velocity);
        entity.hurtMarked = true;
        owner.playSound(SoundEvents.CHAIN_FALL, 1.5f, 0.7f);
    }

    /**
     * Путь в клетку снаружи корпуса: сначала под машину, в точку прямо под клеткой низко над
     * землёй, потом отвесно вверх к свободному сиденью (клетка висит за корпусом).
     */
    private void planDelivery(ServerLevel level) {
        int seat = Math.min(owner.cageCount(), TripodGeometry.CAGE_SEATS_PX.size() - 1);
        Vec3 seatPos = TripodGeometry.modelPoint(owner.position(), TripodGeometry.CAGE_SEATS_PX.get(seat),
                owner.yHeadRot);
        cageTop = seatPos.add(0.0, HANG_DROP + held.getBbHeight(), 0.0);
        double low = groundBelow(level, new Vec3(seatPos.x, seatPos.y - 2.0, seatPos.z)) + UNDER_HEIGHT
                + held.getBbHeight();
        under = new Vec3(seatPos.x, Math.min(Math.max(low, deliverFrom.y), cageTop.y), seatPos.z);
    }

    /** Точка пути «откуда — под клетку — к сиденью» на доле t. */
    private Vec3 deliveryPoint(float t) {
        if (t < UNDER_SHARE) {
            return arc(deliverFrom, under, smooth(t / UNDER_SHARE), 1.0);
        }
        return under.lerp(cageTop, smooth((t - UNDER_SHARE) / (1.0f - UNDER_SHARE)));
    }

    /** Отнести пойманного к свободному сиденью клетки и вернуться тем же путём. */
    private void deliver(ServerLevel level) {
        if (delivering > 0) {
            if (held == null) {
                returning = (int) (RETURN_TICKS * (1.0f - delivering / (float) DELIVER_TICKS)) + 1;
                delivering = 0;
                return;
            }
            delivering--;
            pos = deliveryPoint(1.0f - delivering / (float) DELIVER_TICKS);
            if (delivering == 0) {
                // Отпущенный над клеткой становится пленником: машина сама сажает его на сиденье
                held = null;
                level.playSound(null, BlockPos.containing(pos), SoundEvents.CHAIN_HIT, SoundSource.HOSTILE,
                        2.0f, 0.5f);
                returning = RETURN_TICKS;
            }
            return;
        }
        returning--;
        pos = deliveryPoint(returning / (float) RETURN_TICKS);
    }

    /** Ломает блок, в который смотрит кончик: держи ЛКМ, время зависит от прочности. */
    private void breakTick(ServerLevel level) {
        BlockHitResult hit = level.clip(new ClipContext(pos, pos.add(lookVector().scale(BREAK_REACH)),
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, owner));
        if (hit.getType() != HitResult.Type.BLOCK) {
            stopBreaking(level);
            return;
        }
        BlockPos at = hit.getBlockPos();
        BlockState block = level.getBlockState(at);
        float hardness = block.getDestroySpeed(level, at);
        if (block.isAir() || hardness < 0.0f) {
            stopBreaking(level);
            return;
        }
        if (!at.equals(breaking)) {
            stopBreaking(level);
            breaking = at.immutable();
            breakProgress = 0.0f;
        }
        breakProgress = Math.min(1.0f, breakProgress + 1.0f / (BREAK_BASE_TICKS + hardness * BREAK_TICKS_PER_HARDNESS));
        level.destroyBlockProgress(breakerId(), at, (int) (breakProgress * 10.0f) - 1);
        if (ticks % 4 == 0) {
            level.playSound(null, at, block.getSoundType(level, at, owner).getHitSound(), SoundSource.BLOCKS,
                    1.0f, 0.6f);
        }
        if (breakProgress >= 1.0f && BlockEditBudget.tryConsume(level, owner)) {
            level.destroyBlock(at, true, owner);
            stopBreaking(level);
        }
    }

    private void stopBreaking(ServerLevel level) {
        if (breaking != null) {
            level.destroyBlockProgress(breakerId(), breaking, -1);
            breaking = null;
            breakProgress = 0.0f;
        }
    }

    /** Свой номер для трещин на блоке, не совпадающий с номерами игроков. */
    private int breakerId() {
        return -1000 - owner.getId();
    }
}
