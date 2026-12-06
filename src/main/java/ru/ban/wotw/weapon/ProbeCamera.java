package ru.ban.wotw.weapon;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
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
 * Камера на щупальце (сервер): опускается на землю перед машиной, ползает по
 * команде пилота в пределах cameraRange, упирается в стены, держится на заданной
 * высоте над полом. Фонарь ставит невидимые блоки света только в воздух и убирает их.
 * Камера неуязвима; сворачивается, когда пилот выбирает другое оружие. Упершись в окно
 * (стекло, стеклянная панель) или деревянную дверь, разбивает их; прочее, железные двери
 * и существ не трогает. Разрушение — через общий бюджет правок и mobGriefing.
 */
public final class ProbeCamera {
    public enum State {
        STOWED, LOWERING, ACTIVE, RETRACTING
    }

    private static final int LOWER_TICKS = 30;
    private static final int RETRACT_TICKS = 24;
    private static final double LANDING_DISTANCE = 6.0;
    private static final double SPEED = 0.32;
    private static final double CLIMB = 0.18;
    private static final double MAX_FALL = 0.5;
    private static final double MIN_HEIGHT = 0.35;
    private static final double MAX_HEIGHT = 8.0;
    private static final double START_HEIGHT = 0.9;
    private static final double HALF = 0.3;
    private static final double GROUND_PROBE = 24.0;
    private static final double LAMP_RANGE = 20.0;
    private static final int LIGHT_LEVEL = 15;
    private static final int LIGHT_INTERVAL = 2;
    private static final String TAG_LIGHTS = "ProbeLights";

    private final TripodEntity owner;
    private State state = State.STOWED;
    private int ticks;
    private Vec3 pos = Vec3.ZERO;
    private Vec3 from = Vec3.ZERO;
    private Vec3 to = Vec3.ZERO;
    private double height = START_HEIGHT;
    private float yaw;
    private float pitch;
    private boolean lamp;
    private boolean debugHeld;
    private final Set<BlockPos> lights = new HashSet<>();

    public ProbeCamera(TripodEntity owner) {
        this.owner = owner;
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

    public boolean lamp() {
        return lamp;
    }

    public int lightCount() {
        return lights.size();
    }

    /** Корень щупальца в мире: спереди под колпаком. */
    public Vec3 root() {
        return TripodGeometry.modelPoint(owner.position(), TripodGeometry.PROBE_ROOT_PX, owner.yHeadRot);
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

    /** Отладка: камера лежит в точке без пилота, пока её не свернут. */
    public void debugPlace(Vec3 at) {
        pos = at;
        yaw = owner.yHeadRot + 180.0f;
        pitch = 10.0f;
        debugHeld = true;
        setState(State.ACTIVE);
    }

    public boolean isDebugHeld() {
        return debugHeld && state == State.ACTIVE;
    }

    /** Мгновенно убрать: пилот вышел, машину сбили. */
    public void stow(ServerLevel level) {
        debugHeld = false;
        setState(State.STOWED);
        lamp = false;
        clearLights(level);
    }

    /**
     * Ввод пилота за тик: forward/strafe — ползти по взгляду, rise/sink — выше/ниже над полом,
     * toggleLamp — щелчок фонаря.
     */
    public void tick(ServerLevel level, float forward, float strafe, boolean rise, boolean sink, float lookYaw,
                     float lookPitch, boolean toggleLamp) {
        ticks++;
        switch (state) {
            case STOWED -> {
                // Свет, оставшийся с прошлого запуска сервера
                if (!lights.isEmpty()) {
                    clearLights(level);
                }
                return;
            }
            case LOWERING -> {
                float t = smooth(ticks / (float) LOWER_TICKS);
                pos = arc(from, to, t, true);
                if (ticks >= LOWER_TICKS) {
                    pos = to;
                    setState(State.ACTIVE);
                }
            }
            case ACTIVE -> {
                yaw = lookYaw;
                pitch = lookPitch;
                if (toggleLamp) {
                    lamp = !lamp;
                    owner.playSound(SoundEvents.LEVER_CLICK, 1.0f, lamp ? 1.4f : 1.0f);
                }
                crawl(level, forward, strafe, rise, sink);
            }
            case RETRACTING -> {
                float t = smooth(ticks / (float) RETRACT_TICKS);
                pos = arc(from, root(), t, false);
                if (ticks >= RETRACT_TICKS) {
                    stow(level);
                    return;
                }
            }
        }
        if (ticks % LIGHT_INTERVAL == 0) {
            updateLights(level);
        }
    }

    private void crawl(ServerLevel level, float forward, float strafe, boolean rise, boolean sink) {
        if (rise) {
            height = Math.min(MAX_HEIGHT, height + CLIMB);
        }
        if (sink) {
            height = Math.max(MIN_HEIGHT, height - CLIMB);
        }
        Vec3 ahead = TripodGeometry.forward(yaw);
        Vec3 right = new Vec3(-ahead.z, 0.0, ahead.x);
        Vec3 wish = ahead.scale(forward).add(right.scale(-strafe));
        if (wish.lengthSqr() > 1.0) {
            wish = wish.normalize();
        }
        double floor = groundBelow(level, pos);
        double dy = Mth.clamp(floor + height - pos.y, -MAX_FALL, CLIMB * 2);
        Vec3 move = new Vec3(wish.x * SPEED, dy, wish.z * SPEED);
        AABB box = new AABB(pos.subtract(HALF, HALF, HALF), pos.add(HALF, HALF, HALF));
        if (wish.lengthSqr() > 0.01) {
            smashAhead(level, box.expandTowards(move.x, 0.0, move.z));
        }
        Vec3 next = pos.add(Entity.collideBoundingBox(null, move, box, level, List.of()));
        // Упёрся в ступеньку — пробует подняться на неё, как моб
        if (wish.lengthSqr() > 0.01 && next.subtract(pos).horizontalDistanceSqr() < 1.0e-4) {
            Vec3 step = Entity.collideBoundingBox(null, new Vec3(0.0, 1.0, 0.0), box, level, List.of());
            AABB raised = box.move(step);
            Vec3 over = Entity.collideBoundingBox(null, new Vec3(move.x, 0.0, move.z), raised, level, List.of());
            if (over.horizontalDistanceSqr() > 1.0e-4) {
                next = pos.add(step).add(over);
            }
        }
        double range = WotwConfig.CAMERA_RANGE.get();
        double after = reach(next);
        if (after <= range || after < reach(pos)) {
            pos = next;
        }
    }

    /** Окна и деревянные двери на пути камеры бьются; дверь выпадает предметом, стекло — нет. */
    private void smashAhead(ServerLevel level, AABB swept) {
        for (BlockPos at : BlockPos.betweenClosed(BlockPos.containing(swept.minX, swept.minY, swept.minZ),
                BlockPos.containing(swept.maxX, swept.maxY, swept.maxZ))) {
            BlockState state = level.getBlockState(at);
            boolean window = state.is(Tags.Blocks.GLASS_BLOCKS) || state.is(Tags.Blocks.GLASS_PANES);
            boolean door = state.is(BlockTags.WOODEN_DOORS);
            if ((window || door) && BlockEditBudget.tryConsume(level, owner)) {
                level.destroyBlock(at.immutable(), door, owner);
            }
        }
    }

    /** Как далеко камера отползла от машины: по горизонтали от её основания. */
    public double reach(Vec3 at) {
        return Math.sqrt(at.subtract(owner.position()).horizontalDistanceSqr());
    }

    /** Высота пола под точкой: первое твёрдое на GROUND_PROBE блоков вниз. */
    private double groundBelow(ServerLevel level, Vec3 at) {
        BlockHitResult hit = level.clip(new ClipContext(at, at.subtract(0.0, GROUND_PROBE, 0.0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner));
        return hit.getType() == HitResult.Type.MISS ? at.y - GROUND_PROBE : hit.getLocation().y;
    }

    /** Путь щупальца: дуга через точку выше прямой, чтобы камера не волочилась сквозь землю. */
    private static Vec3 arc(Vec3 a, Vec3 b, float t, boolean lowering) {
        double lift = (lowering ? 2.0 : 3.0) * 4.0 * t * (1.0 - t);
        return a.lerp(b, t).add(0.0, lift, 0.0);
    }

    private static float smooth(float t) {
        t = Mth.clamp(t, 0.0f, 1.0f);
        return t * t * (3.0f - 2.0f * t);
    }

    private void setState(State next) {
        state = next;
        ticks = 0;
    }

    public Vec3 lookVector() {
        return Vec3.directionFromRotation(pitch, yaw);
    }

    /** Свет: у самой камеры и в пятне, куда бьёт луч; только в воздухе, старые блоки убираются. */
    private void updateLights(ServerLevel level) {
        Set<BlockPos> wanted = new HashSet<>();
        if (lamp && state == State.ACTIVE && WotwConfig.CAMERA_LAMP_LIGHT.get()) {
            wanted.add(BlockPos.containing(pos));
            Vec3 end = pos.add(lookVector().scale(LAMP_RANGE));
            BlockHitResult hit = level.clip(new ClipContext(pos, end, ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.ANY, owner));
            Vec3 spot = hit.getType() == HitResult.Type.MISS ? end : hit.getLocation();
            double length = spot.distanceTo(pos);
            Vec3 back = lookVector().scale(0.6);
            wanted.add(BlockPos.containing(spot.subtract(back)));
            if (length > 8.0) {
                wanted.add(BlockPos.containing(pos.add(lookVector().scale(length * 0.5))));
            }
        }
        for (BlockPos old : Set.copyOf(lights)) {
            if (!wanted.contains(old)) {
                removeLight(level, old);
            }
        }
        BlockState light = Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, LIGHT_LEVEL);
        for (BlockPos at : wanted) {
            if (!lights.contains(at) && level.isLoaded(at) && level.getBlockState(at).isAir()) {
                level.setBlock(at, light, 3);
                lights.add(at);
            }
        }
    }

    private void removeLight(ServerLevel level, BlockPos at) {
        lights.remove(at);
        if (level.isLoaded(at) && level.getBlockState(at).is(Blocks.LIGHT)) {
            level.setBlock(at, Blocks.AIR.defaultBlockState(), 3);
        }
    }

    public void clearLights(ServerLevel level) {
        for (BlockPos at : Set.copyOf(lights)) {
            removeLight(level, at);
        }
    }

    /** Блоки света переживают перезапуск в NBT машины, чтобы их можно было убрать. */
    public void save(CompoundTag tag) {
        if (lights.isEmpty()) {
            return;
        }
        ListTag list = new ListTag();
        for (BlockPos at : lights) {
            list.add(NbtUtils.writeBlockPos(at));
        }
        tag.put(TAG_LIGHTS, list);
    }

    public void load(CompoundTag tag) {
        lights.clear();
        if (!tag.contains(TAG_LIGHTS, Tag.TAG_LIST)) {
            return;
        }
        ListTag list = tag.getList(TAG_LIGHTS, Tag.TAG_INT_ARRAY);
        for (int i = 0; i < list.size(); i++) {
            int[] xyz = list.getIntArray(i);
            if (xyz.length == 3) {
                lights.add(new BlockPos(xyz[0], xyz[1], xyz[2]));
            }
        }
    }
}
