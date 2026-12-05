package ru.ban.wotw;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;
import ru.ban.wotw.block.BlackPowderLayerBlock;
import ru.ban.wotw.block.RedWeedBlock;
import ru.ban.wotw.block.RedWeedMatBlock;

public final class WotwBlocks {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(WotwMod.MODID);

    public static final DeferredBlock<BlackPowderLayerBlock> BLACK_POWDER = BLOCKS.registerBlock("black_powder",
            BlackPowderLayerBlock::new, BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_BLACK)
                    .strength(0.1f)
                    .sound(SoundType.SAND)
                    .pushReaction(PushReaction.DESTROY)
                    .replaceable());

    public static final DeferredBlock<RedWeedBlock> RED_WEED = BLOCKS.registerBlock("red_weed", RedWeedBlock::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_RED)
                    .noCollission()
                    .instabreak()
                    .sound(SoundType.WET_GRASS)
                    .offsetType(BlockBehaviour.OffsetType.XZ)
                    .pushReaction(PushReaction.DESTROY)
                    .replaceable());

    public static final DeferredBlock<RedWeedMatBlock> RED_WEED_MAT = BLOCKS.registerBlock("red_weed_mat",
            RedWeedMatBlock::new, BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_RED)
                    .instabreak()
                    .sound(SoundType.LILY_PAD)
                    .noOcclusion()
                    .pushReaction(PushReaction.DESTROY));

    private WotwBlocks() {
    }

    public static Iterable<Block> all() {
        return BLOCKS.getEntries().stream().map(holder -> (Block) holder.get())::iterator;
    }

    static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
    }
}
