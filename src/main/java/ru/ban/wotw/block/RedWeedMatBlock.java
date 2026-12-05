package ru.ban.wotw.block;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.WaterlilyBlock;
import net.minecraft.world.level.block.state.BlockState;
import ru.ban.wotw.world.RedWeed;

/** Красная трава на воде: сплошной подушкой затягивает реки и пруды (по роману душит Темзу). */
public class RedWeedMatBlock extends WaterlilyBlock {
    public static final MapCodec<WaterlilyBlock> CODEC = simpleCodec(RedWeedMatBlock::new);

    public RedWeedMatBlock(Properties properties) {
        super(properties);
    }

    @Override
    public MapCodec<WaterlilyBlock> codec() {
        return CODEC;
    }

    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return true;
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        RedWeed.spreadFrom(level, pos, random);
    }
}
