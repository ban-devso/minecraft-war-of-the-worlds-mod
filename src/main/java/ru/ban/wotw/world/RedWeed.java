package ru.ban.wotw.world;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.levelgen.Heightmap;
import ru.ban.wotw.WotwBlocks;

/**
 * Красная трава: занесена марсианами и держится воды. Сеется вокруг машин и
 * цилиндров, расползается сама. Все изменения — через бюджет и mobGriefing.
 */
public final class RedWeed {
    /** На суше трава приживается не дальше стольких блоков от воды. */
    private static final int WATER_REACH = 5;
    private static final int SPREAD = 2;
    private static final int WATER_SEARCH = 6;
    private static final int WATER_SEARCH_TRIES = 6;

    private RedWeed() {
    }

    /** Несколько попыток посеять траву в радиусе от точки (машина, цилиндр). */
    public static void seed(ServerLevel level, BlockPos centre, int radius, int attempts, RandomSource random) {
        // После микробов трава только белеет и гибнет, новой не прорастает
        if (InvasionManager.microbesActive(level)) {
            return;
        }
        for (int i = 0; i < attempts; i++) {
            int x = centre.getX() + random.nextInt(radius * 2 + 1) - radius;
            int z = centre.getZ() + random.nextInt(radius * 2 + 1) - radius;
            BlockPos water = findWater(level, x, z, random);
            if (water != null) {
                tryGrow(level, water.above());
            }
        }
    }

    /** Ближайшая к точке поверхность воды (или берег рядом с ней) в квадрате ±6 блоков. */
    private static BlockPos findWater(ServerLevel level, int x, int z, RandomSource random) {
        for (int i = 0; i < WATER_SEARCH_TRIES; i++) {
            int dx = random.nextInt(WATER_SEARCH * 2 + 1) - WATER_SEARCH;
            int dz = random.nextInt(WATER_SEARCH * 2 + 1) - WATER_SEARCH;
            BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    new BlockPos(x + dx, 0, z + dz)).below();
            if (level.getFluidState(top).is(FluidTags.WATER)) {
                // Поверхность воды или соседний берег — трава держится воды
                return random.nextBoolean() ? top : shore(level, top, random);
            }
        }
        return null;
    }

    private static BlockPos shore(ServerLevel level, BlockPos water, RandomSource random) {
        BlockPos side = water.offset(random.nextInt(5) - 2, 0, random.nextInt(5) - 2);
        return level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, side).below();
    }

    /** Трава, тронутая микробами: белеет, потом сгнивает (по роману белая и хрупкая). */
    public static final BooleanProperty BLEACHED = BooleanProperty.create("bleached");

    /** Случайный тик: пока марсиане живы — расползается, после микробов белеет и исчезает. */
    public static void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!InvasionManager.microbesActive(level)) {
            if (!state.getValue(BLEACHED)) {
                spreadFrom(level, pos, random);
            }
            return;
        }
        if (!state.getValue(BLEACHED)) {
            level.setBlock(pos, state.setValue(BLEACHED, true), 3);
        } else {
            level.removeBlock(pos, false);
        }
    }

    /** Случайный тик травы: побег на соседнюю клетку. */
    public static void spreadFrom(ServerLevel level, BlockPos pos, RandomSource random) {
        BlockPos near = pos.offset(random.nextInt(SPREAD * 2 + 1) - SPREAD, random.nextInt(3) - 1,
                random.nextInt(SPREAD * 2 + 1) - SPREAD);
        tryGrow(level, near);
    }

    /** Ставит траву в клетку над землёй у воды или подушку на воду, если там пусто. */
    private static boolean tryGrow(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos) || !level.getBlockState(pos).isAir()) {
            return false;
        }
        BlockState below = level.getBlockState(pos.below());
        BlockState state;
        if (below.getFluidState().is(FluidTags.WATER) && below.getFluidState().isSource()) {
            state = WotwBlocks.RED_WEED_MAT.get().defaultBlockState();
        } else {
            state = WotwBlocks.RED_WEED.get().defaultBlockState();
            if (!state.canSurvive(level, pos) || !nearWater(level, pos)) {
                return false;
            }
        }
        if (!state.canSurvive(level, pos) || !BlockEditBudget.tryConsume(level, null)) {
            return false;
        }
        return level.setBlock(pos, state, 3);
    }

    private static boolean nearWater(ServerLevel level, BlockPos pos) {
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-WATER_REACH, -2, -WATER_REACH),
                pos.offset(WATER_REACH, 1, WATER_REACH))) {
            if (level.getFluidState(p).is(FluidTags.WATER)) {
                return true;
            }
        }
        return false;
    }
}
