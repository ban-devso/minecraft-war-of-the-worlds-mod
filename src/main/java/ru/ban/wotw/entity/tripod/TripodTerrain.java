package ru.ban.wotw.entity.tripod;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;

/** Чтение рельефа по карте высот: где встанет стопа и что под ней. */
public final class TripodTerrain {
    private static final int MAX_FLUID_SCAN = 48;

    /**
     * @param ground     высота твёрдой опоры (дно под водой)
     * @param fluidDepth глубина жидкости над опорой
     */
    public record Surface(int ground, int fluidDepth, boolean lava) {
    }

    private TripodTerrain() {
    }

    /**
     * @return {@code null}, если чанк не загружен или (на сервере) сущности в нём
     *         не обновляются: туда триножник не идёт, иначе замрёт на границе.
     */
    public static Surface sample(Level level, double x, double z) {
        int bx = Mth.floor(x);
        int bz = Mth.floor(z);
        if (!level.hasChunk(SectionPos.blockToSectionCoord(bx), SectionPos.blockToSectionCoord(bz))) {
            return null;
        }
        if (level instanceof ServerLevel server && !server.isPositionEntityTicking(new BlockPos(bx, 0, bz))) {
            return null;
        }
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(bx, top - 1, bz);
        int depth = 0;
        boolean lava = false;
        while (depth < MAX_FLUID_SCAN && pos.getY() > level.getMinBuildHeight()) {
            BlockState state = level.getBlockState(pos);
            FluidState fluid = state.getFluidState();
            if (fluid.isEmpty() || state.blocksMotion()) {
                break;
            }
            lava |= fluid.is(FluidTags.LAVA);
            depth++;
            pos.move(0, -1, 0);
        }
        return new Surface(top - depth, depth, lava);
    }
}
