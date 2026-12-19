package ru.ban.wotw.block;


import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.WaterlilyBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import ru.ban.wotw.world.RedWeed;

/** Красная трава на воде: сплошной подушкой затягивает реки и пруды (по роману душит Темзу). */
public class RedWeedMatBlock extends WaterlilyBlock {
    public RedWeedMatBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(RedWeed.BLEACHED, false));
    }

    @Override
    public boolean isRandomlyTicking(BlockState state) {
        return true;
    }

    @Override
    public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        RedWeed.tick(state, level, pos, random);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(RedWeed.BLEACHED);
    }
}
