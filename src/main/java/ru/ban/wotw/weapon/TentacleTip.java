package ru.ban.wotw.weapon;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import ru.ban.wotw.config.WotwConfig;
import ru.ban.wotw.entity.TripodEntity;
import ru.ban.wotw.entity.tripod.TripodGeometry;
import ru.ban.wotw.world.BlockEditBudget;

/**
 * Управляемый кончик щупальца (сервер): опускается на землю перед машиной, ползает по
 * команде пилота в пределах cameraRange (по горизонтали от машины), упирается в стены,
 * перелезает ступеньку, держится на заданной высоте над полом, сворачивается обратно.
 * Окна и деревянные двери на пути бьёт через бюджет правок и mobGriefing.
 */
public abstract class TentacleTip {
    public enum State {
        STOWED, LOWERING, ACTIVE, RETRACTING
    }

    private static final int LOWER_TICKS = 30;
    private static final int RETRACT_TICKS = 24;
    private static final double LANDING_DISTANCE = 6.0;
    private static final double MAX_FALL = 0.5;
    private static final double START_HEIGHT = 0.9;
    private static final double GROUND_PROBE = 24.0;

    protected final TripodEntity owner;
    protected State state = State.STOWED;
    protected int ticks;
    protected Vec3 pos = Vec3.ZERO;
    protected Vec3 from = Vec3.ZERO;
    private Vec3 to = Vec3.ZERO;
    protected double height = START_HEIGHT;
    protected float yaw;
    protected float pitch;

    protected TentacleTip(TripodEntity owner) {
        this.owner = owner;
    }

    /** Точка крепления щупальца в пикселях модели. */
    protected abstract Vec3 rootPx();

    protected abstract double speed();

    protected abstract double climb();

    protected abstract double minHeight();

    protected abstract double maxHeight();

    /** Полуразмер коробки кончика для столкновений. */
    protected abstract double half();

    /** Что висит под кончиком и тоже должно проходить в проёмы (по умолчанию ничего). */
    protected AABB collisionBox(Vec3 at) {
        double half = half();
        return new AABB(at.subtract(half, half, half), at.add(half, half, half));
    }

    public State state() {
        return state;
    }

    public Vec3 position() {
        return state == State.STOWED ? root() : pos;
    }

    public float yaw() {
        return yaw;
    }

    public float pitch() {
        return pitch;
    }

    public Vec3 lookVector() {
        return Vec3.directionFromRotation(pitch, yaw);
    }

    public Vec3 root() {
        return TripodGeometry.modelPoint(owner.position(), rootPx(), rootYaw());
    }

    /** Поворот, с которым крепление ходит: колпак или корпус. */
    protected float rootYaw() {
        return owner.yHeadRot;
    }

    public void deploy(ServerLevel level) {
        if (state != State.STOWED) {
            return;
        }
        from = root();
        Vec3 ahead = owner.position().add(TripodGeometry.forward(owner.yHeadRot).scale(LANDING_DISTANCE));
        to = new Vec3(ahead.x, groundBelow(level, new Vec3(ahead.x, from.y, ahead.z)) + START_HEIGHT, ahead.z);
        pos = from;
        height = START_HEIGHT;
        yaw = owner.yHeadRot;
        pitch = 0.0f;
        setState(State.LOWERING);
        owner.playSound(SoundEvents.CHAIN_PLACE, 2.0f, 0.7f);
    }

    public void retract() {
        if (state == State.LOWERING || state == State.ACTIVE) {
            from = pos;
            setState(State.RETRACTING);
            owner.playSound(SoundEvents.CHAIN_PLACE, 2.0f, 0.5f);
        }
    }

    /** Мгновенно убрать: пилот вышел, машину сбили. */
    public void stow(ServerLevel level) {
        setState(State.STOWED);
    }

    /** Шаг состояний; в ACTIVE — поворот по взгляду и ход по вводу пилота. */
    protected void step(ServerLevel level, float forward, float strafe, boolean rise, boolean sink, float lookYaw,
                        float lookPitch) {
        ticks++;
        switch (state) {
            case STOWED -> {
            }
            case LOWERING -> {
                float t = smooth(ticks / (float) LOWER_TICKS);
                pos = arc(from, to, t, 2.0);
                if (ticks >= LOWER_TICKS) {
                    pos = to;
                    setState(State.ACTIVE);
                }
            }
            case ACTIVE -> {
                yaw = lookYaw;
                pitch = lookPitch;
                crawl(level, forward, strafe, rise, sink);
            }
            case RETRACTING -> {
                float t = smooth(ticks / (float) RETRACT_TICKS);
                pos = arc(from, root(), t, 3.0);
                if (ticks >= RETRACT_TICKS) {
                    stow(level);
                }
            }
        }
    }

    protected void crawl(ServerLevel level, float forward, float strafe, boolean rise, boolean sink) {
        if (rise) {
            height = Math.min(maxHeight(), height + climb());
        }
        if (sink) {
            height = Math.max(minHeight(), height - climb());
        }
        height = Mth.clamp(height, minHeight(), maxHeight());
        Vec3 ahead = TripodGeometry.forward(yaw);
        Vec3 right = new Vec3(-ahead.z, 0.0, ahead.x);
        Vec3 wish = ahead.scale(forward).add(right.scale(-strafe));
        if (wish.lengthSqr() > 1.0) {
            wish = wish.normalize();
        }
        AABB box = collisionBox(pos);
        // Высота — от пола до центра кончика; то, что висит под ним, поднимает его выше
        double hanging = pos.y - box.minY - half();
        double dy = Mth.clamp(groundBelow(level, pos) + height + hanging - pos.y, -MAX_FALL, climb() * 2);
        Vec3 move = new Vec3(wish.x * speed(), dy, wish.z * speed());
        if (wish.lengthSqr() > 0.01) {
            smashAhead(level, box.expandTowards(move.x, 0.0, move.z));
        }
        Vec3 next = pos.add(Entity.collideBoundingBox(null, move, box, level, List.of()));
        // Упёрся в ступеньку — пробует подняться на неё, как моб
        if (wish.lengthSqr() > 0.01 && next.subtract(pos).horizontalDistanceSqr() < 1.0e-4) {
            Vec3 stepUp = Entity.collideBoundingBox(null, new Vec3(0.0, 1.0, 0.0), box, level, List.of());
            AABB raised = box.move(stepUp);
            Vec3 over = Entity.collideBoundingBox(null, new Vec3(move.x, 0.0, move.z), raised, level, List.of());
            if (over.horizontalDistanceSqr() > 1.0e-4) {
                next = pos.add(stepUp).add(over);
            }
        }
        double range = WotwConfig.CAMERA_RANGE.get();
        double after = reach(next);
        if (after <= range || after < reach(pos)) {
            pos = next;
        }
    }

    /** Окна и деревянные двери на пути бьются; дверь выпадает предметом, стекло — нет. */
    private void smashAhead(ServerLevel level, AABB swept) {
        for (BlockPos at : BlockPos.betweenClosed(BlockPos.containing(swept.minX, swept.minY, swept.minZ),
                BlockPos.containing(swept.maxX, swept.maxY, swept.maxZ))) {
            BlockState block = level.getBlockState(at);
            boolean window = block.is(Tags.Blocks.GLASS_BLOCKS) || block.is(Tags.Blocks.GLASS_PANES);
            boolean door = block.is(BlockTags.WOODEN_DOORS);
            if ((window || door) && BlockEditBudget.tryConsume(level, owner)) {
                level.destroyBlock(at.immutable(), door, owner);
            }
        }
    }

    /** Как далеко кончик отполз от машины: по горизонтали от её основания. */
    public double reach(Vec3 at) {
        return Math.sqrt(at.subtract(owner.position()).horizontalDistanceSqr());
    }

    /** Высота пола под точкой: первое твёрдое на GROUND_PROBE блоков вниз. */
    protected double groundBelow(ServerLevel level, Vec3 at) {
        BlockHitResult hit = level.clip(new ClipContext(at, at.subtract(0.0, GROUND_PROBE, 0.0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner));
        return hit.getType() == HitResult.Type.MISS ? at.y - GROUND_PROBE : hit.getLocation().y;
    }

    /** Путь щупальца: дуга через точку выше прямой, чтобы кончик не волочился сквозь землю. */
    protected static Vec3 arc(Vec3 a, Vec3 b, float t, double lift) {
        return a.lerp(b, t).add(0.0, lift * 4.0 * t * (1.0 - t), 0.0);
    }

    protected static float smooth(float t) {
        t = Mth.clamp(t, 0.0f, 1.0f);
        return t * t * (3.0f - 2.0f * t);
    }

    protected void setState(State next) {
        state = next;
        ticks = 0;
    }
}
