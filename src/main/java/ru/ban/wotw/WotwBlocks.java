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

/** Красная трава появится на M4. */
public final class WotwBlocks {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(WotwMod.MODID);

    public static final DeferredBlock<BlackPowderLayerBlock> BLACK_POWDER = BLOCKS.registerBlock("black_powder",
            BlackPowderLayerBlock::new, BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_BLACK)
                    .strength(0.1f)
                    .sound(SoundType.SAND)
                    .pushReaction(PushReaction.DESTROY)
                    .replaceable());

    private WotwBlocks() {
    }

    public static Iterable<Block> all() {
        return BLOCKS.getEntries().stream().map(holder -> (Block) holder.get())::iterator;
    }

    static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
    }
}
