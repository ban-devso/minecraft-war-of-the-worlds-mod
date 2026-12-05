package ru.ban.wotw.world;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Кратер от цилиндра. Рваный край и неровная глубина (шум по направлению),
 * оплавленное дно (чернокамень, базальт, магма в центре), склоны из земли и
 * гравия, вал с булыжником, выброшенные обломки до 2,2 радиуса, выжженная трава
 * и тлеющий огонь у края. Изменения считаются один раз и применяются порциями за тик.
 */
public final class CraterGenerator {
    private record Edit(BlockPos pos, BlockState state, double order) {
    }

    private static final int HARMONICS = 5;
    private static final double EJECTA_REACH = 2.2;
    private static final double EJECTA_DENSITY = 0.09;
    private static final double SCORCH_REACH = 1.7;
    private static final double FIRE_CHANCE = 0.07;
    private static final int CLEAR_ABOVE = 8;

    private final List<Edit> edits = new ArrayList<>();
    private final double[] phase = new double[HARMONICS];
    private final double[] amplitude = new double[HARMONICS];
    private int next;

    public CraterGenerator(ServerLevel level, BlockPos centre, int radius, int depth, RandomSource random) {
        for (int k = 0; k < HARMONICS; k++) {
            phase[k] = random.nextDouble() * Math.PI * 2;
            amplitude[k] = 0.10 / (k + 1) * (0.5 + random.nextDouble());
        }
        int rim = Math.max(2, radius / 3);
        int reach = (int) Math.ceil(radius * EJECTA_REACH);
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                double dist = Math.sqrt(dx * dx + dz * dz);
                double edge = radius * (1.0 + jag(Math.atan2(dz, dx)));
                double r = dist / edge;
                int x = centre.getX() + dx;
                int z = centre.getZ() + dz;
                int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
                if (r <= 1.0) {
                    bowl(level, x, z, surface, r, dist, depth, random);
                } else if (dist <= edge + rim) {
                    mound(x, z, surface, (dist - edge) / rim, 1.0 + 2.5 * jag(Math.atan2(dz, dx) * 1.7 + 1.0),
                            dist, random);
                } else if (dist <= radius * EJECTA_REACH) {
                    outskirts(level, x, z, surface, dist / radius, dist, random);
                }
            }
        }
        // Изнутри наружу: воронка расходится от удара
        edits.sort(Comparator.comparingDouble(Edit::order));
    }

    /** Отклонение края кратера от круга по направлению (доля радиуса). */
    private double jag(double angle) {
        double sum = 0.0;
        for (int k = 0; k < HARMONICS; k++) {
            sum += amplitude[k] * Math.sin(angle * (k + 2) + phase[k]);
        }
        return sum;
    }

    private void bowl(ServerLevel level, int x, int z, int surface, double r, double order, int depth,
                      RandomSource random) {
        int dig = (int) Math.round(depth * (1.0 - r * r) + random.nextDouble() * 1.2 - 0.4);
        for (int y = surface + CLEAR_ABOVE; y > surface - dig; y--) {
            add(x, y, z, Blocks.AIR.defaultBlockState(), order);
        }
        int floor = surface - dig;
        add(x, floor, z, floor(random, r), order + 0.1);
        // Под оплавленной коркой — спёкшийся слой
        if (r < 0.6 && random.nextFloat() < 0.5f) {
            add(x, floor - 1, z, Blocks.BLACKSTONE.defaultBlockState(), order + 0.1);
        }
    }

    private static BlockState floor(RandomSource random, double r) {
        float roll = random.nextFloat();
        if (r < 0.3) {
            // Центр удара: оплавлено, местами ещё светится магма
            return roll < 0.25 ? Blocks.MAGMA_BLOCK.defaultBlockState()
                    : roll < 0.6 ? Blocks.BLACKSTONE.defaultBlockState()
                    : roll < 0.85 ? Blocks.BASALT.defaultBlockState() : Blocks.SMOOTH_BASALT.defaultBlockState();
        }
        if (r < 0.65) {
            return roll < 0.1 ? Blocks.MAGMA_BLOCK.defaultBlockState()
                    : roll < 0.4 ? Blocks.BLACKSTONE.defaultBlockState()
                    : roll < 0.7 ? Blocks.COARSE_DIRT.defaultBlockState() : Blocks.GRAVEL.defaultBlockState();
        }
        return roll < 0.45 ? Blocks.COARSE_DIRT.defaultBlockState()
                : roll < 0.75 ? Blocks.GRAVEL.defaultBlockState()
                : roll < 0.9 ? Blocks.TUFF.defaultBlockState() : Blocks.ROOTED_DIRT.defaultBlockState();
    }

    /**
     * Вал выброшенного грунта: выше у края, плавно спадает наружу; высота меняется по
     * направлению шумом, а не по столбцам — без частокола из одиночных столбиков.
     */
    private void mound(int x, int z, int surface, double t, double swell, double order, RandomSource random) {
        double profile = 3.0 * swell * (1.0 - t * t) * (0.55 + 0.45 * Math.min(1.0, t * 3.0 + 0.4));
        int height = (int) Math.round(Math.max(0.0, profile + random.nextDouble() * 0.5 - 0.25));
        for (int y = surface + 1; y <= surface + height; y++) {
            float roll = random.nextFloat();
            BlockState soil = roll < 0.35 ? Blocks.COARSE_DIRT.defaultBlockState()
                    : roll < 0.6 ? Blocks.DIRT.defaultBlockState()
                    : roll < 0.8 ? Blocks.GRAVEL.defaultBlockState() : Blocks.COBBLESTONE.defaultBlockState();
            add(x, y, z, soil, order);
        }
        add(x, surface + height + 1, z, random.nextFloat() < FIRE_CHANCE ? Blocks.FIRE.defaultBlockState()
                : Blocks.AIR.defaultBlockState(), order);
    }

    /** За валом: выжженная трава, тлеющий огонь и отдельные выброшенные обломки. */
    private void outskirts(ServerLevel level, int x, int z, int surface, double reach, double order,
                           RandomSource random) {
        BlockPos top = new BlockPos(x, surface, z);
        BlockState ground = level.getBlockState(top);
        if (reach <= SCORCH_REACH && ground.is(BlockTags.DIRT) && random.nextDouble() < 1.6 - reach * 0.7) {
            add(x, surface, z, random.nextFloat() < 0.6f ? Blocks.COARSE_DIRT.defaultBlockState()
                    : Blocks.PODZOL.defaultBlockState(), order);
            BlockState above = level.getBlockState(top.above());
            if (above.canBeReplaced() || above.is(BlockTags.FLOWERS)) {
                add(x, surface + 1, z, random.nextDouble() < FIRE_CHANCE * (SCORCH_REACH - reach)
                        ? Blocks.FIRE.defaultBlockState() : Blocks.AIR.defaultBlockState(), order);
            }
        }
        if (random.nextDouble() < EJECTA_DENSITY * (EJECTA_REACH - reach) / (EJECTA_REACH - 1.0)) {
            float roll = random.nextFloat();
            BlockState chunk = roll < 0.35 ? Blocks.COBBLESTONE.defaultBlockState()
                    : roll < 0.6 ? Blocks.GRAVEL.defaultBlockState()
                    : roll < 0.8 ? Blocks.COARSE_DIRT.defaultBlockState() : Blocks.BLACKSTONE.defaultBlockState();
            add(x, surface + 1, z, chunk, order + 0.5);
        }
    }

    private void add(int x, int y, int z, BlockState state, double order) {
        edits.add(new Edit(new BlockPos(x, y, z), state, order));
    }

    /** Применяет до count изменений; true — кратер готов. */
    public boolean tick(ServerLevel level, int count) {
        for (int i = 0; i < count && next < edits.size(); i++, next++) {
            Edit edit = edits.get(next);
            BlockState current = level.getBlockState(edit.pos());
            if (!level.isLoaded(edit.pos()) || current.is(Blocks.BEDROCK)) {
                continue;
            }
            // Воздух поверх воздуха не ставим — меньше лишних обновлений
            if (edit.state().isAir() && current.isAir()) {
                continue;
            }
            level.setBlock(edit.pos(), edit.state(), 2);
        }
        return next >= edits.size();
    }
}
