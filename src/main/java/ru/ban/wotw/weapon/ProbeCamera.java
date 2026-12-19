package ru.ban.wotw.weapon;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import ru.ban.wotw.config.WotwConfig;
import ru.ban.wotw.entity.TripodEntity;
import ru.ban.wotw.entity.tripod.TripodGeometry;

/**
 * Камера на щупальце (сервер): кончик-камера ползает по команде пилота (см. TentacleTip).
 * Фонарь ставит невидимые блоки света только в воздух и убирает их. Камера неуязвима;
 * сворачивается, когда пилот выбирает другое оружие.
 */
public final class ProbeCamera extends TentacleTip {
    private static final double SPEED = 0.32;
    private static final double CLIMB = 0.18;
    private static final double MIN_HEIGHT = 0.35;
    private static final double MAX_HEIGHT = 8.0;
    private static final double HALF = 0.3;
    private static final double LAMP_RANGE = 20.0;
    private static final int LIGHT_LEVEL = 15;
    private static final int LIGHT_INTERVAL = 2;
    private static final String TAG_LIGHTS = "ProbeLights";

    private boolean lamp;
    private boolean debugHeld;
    private final Set<BlockPos> lights = new HashSet<>();

    public ProbeCamera(TripodEntity owner) {
        super(owner);
    }

    @Override
    protected Vec3 rootPx() {
        return TripodGeometry.PROBE_ROOT_PX;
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

    public boolean lamp() {
        return lamp;
    }

    public int lightCount() {
        return lights.size();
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

    @Override
    public void stow(ServerLevel level) {
        super.stow(level);
        debugHeld = false;
        lamp = false;
        clearLights(level);
    }

    /**
     * Ввод пилота за тик: forward/strafe — ползти по взгляду, rise/sink — выше/ниже над полом,
     * toggleLamp — щелчок фонаря.
     */
    public void tick(ServerLevel level, float forward, float strafe, boolean rise, boolean sink, float lookYaw,
                     float lookPitch, boolean toggleLamp) {
        if (state == State.STOWED) {
            // Свет, оставшийся с прошлого запуска сервера
            if (!lights.isEmpty()) {
                clearLights(level);
            }
            return;
        }
        if (state == State.ACTIVE && toggleLamp) {
            lamp = !lamp;
            owner.playSound(SoundEvents.LEVER_CLICK, 1.0f, lamp ? 1.4f : 1.0f);
        }
        step(level, forward, strafe, rise, sink, lookYaw, lookPitch);
        if (state != State.STOWED && ticks % LIGHT_INTERVAL == 0) {
            updateLights(level);
        }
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
            list.add(new IntArrayTag(new int[] {at.getX(), at.getY(), at.getZ()}));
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
