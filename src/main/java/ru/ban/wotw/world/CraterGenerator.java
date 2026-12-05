package ru.ban.wotw.world;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Кратер от цилиндра: чаша, выброшенный вал по краю и обугленное дно.
 * Изменения считаются один раз и применяются порциями за тик (не TNT и без лагов).
 */
public final class CraterGenerator {
    private record Edit(BlockPos pos, BlockState state, double order) {
    }

    private final List<Edit> edits = new ArrayList<>();
    private int next;

    public CraterGenerator(ServerLevel level, BlockPos centre, int radius, int depth, RandomSource random) {
        int rim = Math.max(2, radius / 3);
        for (int dx = -radius - rim; dx <= radius + rim; dx++) {
            for (int dz = -radius - rim; dz <= radius + rim; dz++) {
                double r = Math.sqrt(dx * dx + dz * dz) + random.nextDouble() * 0.8;
                int x = centre.getX() + dx;
                int z = centre.getZ() + dz;
                int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
                if (r <= radius) {
                    double t = r / radius;
                    int dig = (int) Math.round(depth * (1.0 - t * t));
                    for (int y = surface; y > surface - dig; y--) {
                        edits.add(new Edit(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), r));
                    }
                    edits.add(new Edit(new BlockPos(x, surface - dig, z), floor(random, t), r + 0.1));
                    // Срыть то, что стояло над землёй (трава, деревья у самого края)
                    for (int y = surface + 1; y <= surface + 4; y++) {
                        edits.add(new Edit(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), r));
                    }
                } else if (r <= radius + rim) {
                    double t = (r - radius) / rim;
                    int mound = (int) Math.round(2.5 * (1.0 - t) + random.nextDouble() * 0.6);
                    for (int y = surface + 1; y <= surface + mound; y++) {
                        BlockState soil = random.nextFloat() < 0.3 ? Blocks.GRAVEL.defaultBlockState()
                                : Blocks.COARSE_DIRT.defaultBlockState();
                        edits.add(new Edit(new BlockPos(x, y, z), soil, r));
                    }
                }
            }
        }
        // Изнутри наружу: воронка расходится от удара
        edits.sort(Comparator.comparingDouble(Edit::order));
    }

    private static BlockState floor(RandomSource random, double t) {
        float roll = random.nextFloat();
        if (t < 0.35 && roll < 0.12) {
            return Blocks.MAGMA_BLOCK.defaultBlockState();
        }
        return roll < 0.45 ? Blocks.COARSE_DIRT.defaultBlockState()
                : roll < 0.75 ? Blocks.GRAVEL.defaultBlockState() : Blocks.BLACKSTONE.defaultBlockState();
    }

    /** Применяет до count изменений; true — кратер готов. */
    public boolean tick(ServerLevel level, int count) {
        for (int i = 0; i < count && next < edits.size(); i++, next++) {
            Edit edit = edits.get(next);
            if (level.isLoaded(edit.pos()) && !level.getBlockState(edit.pos()).is(Blocks.BEDROCK)) {
                level.setBlock(edit.pos(), edit.state(), 2);
            }
        }
        return next >= edits.size();
    }
}
