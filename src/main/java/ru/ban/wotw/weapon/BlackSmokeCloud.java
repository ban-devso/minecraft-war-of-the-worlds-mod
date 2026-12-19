package ru.ban.wotw.weapon;

import java.util.Arrays;
import java.util.List;

import it.unimi.dsi.fastutil.longs.Long2FloatMap;
import it.unimi.dsi.fastutil.longs.Long2FloatOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import ru.ban.wotw.WotwBlocks;
import ru.ban.wotw.WotwDamageTypes;
import ru.ban.wotw.WotwParticles;
import ru.ban.wotw.config.WotwConfig;
import ru.ban.wotw.entity.TripodEntity;
import ru.ban.wotw.world.BlockEditBudget;

/**
 * Облако чёрного дыма: сетка плотности по блокам. Газ тяжёлый — стекает вниз
 * и растекается по низинам, медленно рассеивается. Вода и дождь осаждают его
 * в слой чёрного порошка.
 */
public final class BlackSmokeCloud {
    private static final int INITIAL_RADIUS = 3;
    private static final float FALL = 0.5f;
    private static final float SPREAD = 0.24f;
    private static final float DECAY = 0.995f;
    private static final float MIN_DENSITY = 0.02f;
    private static final float HARMFUL_DENSITY = 0.2f;
    private static final float RAIN_WASH_CHANCE = 0.3f;
    private static final float DEPOSIT_CHANCE = 0.2f;
    private static final int WITHER_TICKS = 60;
    private static final int PARTICLE_CELLS = 48;
    private static final int PARTICLES_PER_CELL = 3;
    private static final double PARTICLE_RANGE = 160.0;

    private final Entity owner;
    private Long2FloatOpenHashMap density = new Long2FloatOpenHashMap();

    /** Начальный клуб — шар вокруг точки удара, только в проходимых клетках. */
    BlackSmokeCloud(ServerLevel level, BlockPos center, Entity owner) {
        this.owner = owner;
        for (BlockPos p : BlockPos.betweenClosed(center.offset(-INITIAL_RADIUS, -1, -INITIAL_RADIUS),
                center.offset(INITIAL_RADIUS, INITIAL_RADIUS, INITIAL_RADIUS))) {
            if (p.distSqr(center) <= INITIAL_RADIUS * INITIAL_RADIUS && passable(level, p)) {
                density.put(p.asLong(), 1.0f);
            }
        }
    }

    public int cells() {
        return density.size();
    }

    /** Габариты облака и плотность для отладки. */
    public String describe() {
        AABB b = bounds();
        if (b == null) {
            return "-";
        }
        double total = 0.0;
        for (float d : density.values()) {
            total += d;
        }
        return String.format("%.0f/%.0f/%.0f..%.0f/%.0f/%.0f mass=%.1f",
                b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ, total);
    }

    public boolean isGone() {
        return density.isEmpty();
    }

    /** Один шаг: стекание, растекание, рассеивание, урон. Вызывается раз в smokeUpdateInterval тиков. */
    void update(ServerLevel level) {
        Long2FloatOpenHashMap next = new Long2FloatOpenHashMap(density.size() * 2);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (Long2FloatMap.Entry e : density.long2FloatEntrySet()) {
            pos.set(BlockPos.of(e.getLongKey()));
            float d = e.getFloatValue();
            if (washedOut(level, pos)) {
                deposit(level, pos);
                continue;
            }
            BlockPos below = pos.below();
            if (passable(level, below)) {
                next.addTo(below.asLong(), d * FALL);
                d *= 1.0f - FALL;
            }
            float share = d * SPREAD / 4.0f;
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                BlockPos side = pos.relative(dir);
                if (passable(level, side)) {
                    next.addTo(side.asLong(), share);
                    d -= share;
                }
            }
            next.addTo(pos.asLong(), d * DECAY);
        }
        next.long2FloatEntrySet().removeIf(e -> e.getFloatValue() < MIN_DENSITY);
        trim(next, WotwConfig.SMOKE_MAX_CELLS.get());
        density = next;
        harm(level);
        show(level);
    }

    private static boolean passable(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        return state.getCollisionShape(level, pos).isEmpty() && state.getFluidState().isEmpty();
    }

    private static boolean washedOut(ServerLevel level, BlockPos pos) {
        if (!level.getBlockState(pos).getFluidState().isEmpty()) {
            return true;
        }
        return level.isRainingAt(pos) && level.random.nextFloat() < RAIN_WASH_CHANCE;
    }

    /** Осаждение: слой порошка на опоре под клеткой, если есть бюджет. */
    private void deposit(ServerLevel level, BlockPos pos) {
        if (level.random.nextFloat() > DEPOSIT_CHANCE) {
            return;
        }
        BlockState powder = WotwBlocks.BLACK_POWDER.get().defaultBlockState();
        BlockPos target = level.getBlockState(pos).isAir() ? pos : pos.above();
        if (level.getBlockState(target).isAir() && powder.canSurvive(level, target)
                && BlockEditBudget.tryConsume(level, owner)) {
            level.setBlockAndUpdate(target, powder);
        }
    }

    /** Оставляет самые густые клетки, если облако разрослось сверх предела. */
    private static void trim(Long2FloatOpenHashMap cells, int max) {
        if (cells.size() <= max) {
            return;
        }
        float[] values = cells.values().toFloatArray();
        Arrays.sort(values);
        float threshold = values[values.length - max];
        cells.long2FloatEntrySet().removeIf(e -> e.getFloatValue() < threshold);
    }

    private void harm(ServerLevel level) {
        AABB bounds = bounds();
        if (bounds == null) {
            return;
        }
        float damage = WotwConfig.SMOKE_DAMAGE.get().floatValue();
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, bounds,
                e -> e.isAlive() && !(e instanceof TripodEntity))) {
            float d = Math.max(density.get(BlockPos.containing(victim.getEyePosition()).asLong()),
                    density.get(victim.blockPosition().asLong()));
            if (d < HARMFUL_DENSITY) {
                continue;
            }
            if (victim.hurt(WotwDamageTypes.source(level, WotwDamageTypes.BLACK_SMOKE, owner), damage * Math.min(1.0f, d))) {
                victim.addEffect(new MobEffectInstance(MobEffects.WITHER, WITHER_TICKS));
            }
        }
    }

    private void show(ServerLevel level) {
        AABB bounds = bounds();
        if (bounds == null) {
            return;
        }
        Vec3 center = bounds.getCenter();
        List<ServerPlayer> viewers = level.getPlayers(p -> p.distanceToSqr(center) < PARTICLE_RANGE * PARTICLE_RANGE);
        if (viewers.isEmpty()) {
            return;
        }
        long[] keys = density.keySet().toLongArray();
        RandomSource random = level.random;
        int shown = Math.min(PARTICLE_CELLS, keys.length);
        for (int i = 0; i < shown; i++) {
            long key = keys[random.nextInt(keys.length)];
            BlockPos p = BlockPos.of(key);
            int count = Math.max(1, Math.round(PARTICLES_PER_CELL * Math.min(1.0f, density.get(key) * 2)));
            for (ServerPlayer viewer : viewers) {
                level.sendParticles(viewer, WotwParticles.BLACK_SMOKE.get(), true, p.getX() + 0.5, p.getY() + 0.5,
                        p.getZ() + 0.5, count, 0.5, 0.4, 0.5, 0.01);
            }
        }
    }

    private AABB bounds() {
        if (density.isEmpty()) {
            return null;
        }
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (long key : density.keySet()) {
            int x = BlockPos.getX(key), y = BlockPos.getY(key), z = BlockPos.getZ(key);
            minX = Math.min(minX, x);
            minY = Math.min(minY, y);
            minZ = Math.min(minZ, z);
            maxX = Math.max(maxX, x);
            maxY = Math.max(maxY, y);
            maxZ = Math.max(maxZ, z);
        }
        return new AABB(minX, minY, minZ, maxX + 1, maxY + 1, maxZ + 1);
    }
}
