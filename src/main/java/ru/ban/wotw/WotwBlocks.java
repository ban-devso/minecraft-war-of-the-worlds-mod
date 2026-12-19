package ru.ban.wotw;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.RegistryObject;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import ru.ban.wotw.block.BlackPowderLayerBlock;
import ru.ban.wotw.block.RedWeedBlock;
import ru.ban.wotw.block.RedWeedMatBlock;

public final class WotwBlocks {
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, WotwMod.MODID);

    public static final RegistryObject<BlackPowderLayerBlock> BLACK_POWDER = BLOCKS.register("black_powder",
            () -> new BlackPowderLayerBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_BLACK)
                    .strength(0.1f)
                    .sound(SoundType.SAND)
                    .pushReaction(PushReaction.DESTROY)
                    .replaceable()));

    public static final RegistryObject<RedWeedBlock> RED_WEED = BLOCKS.register("red_weed", () -> new RedWeedBlock(
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_RED)
                    .noCollission()
                    .instabreak()
                    .sound(SoundType.WET_GRASS)
                    .offsetType(BlockBehaviour.OffsetType.XZ)
                    .pushReaction(PushReaction.DESTROY)
                    .replaceable()));

    public static final RegistryObject<RedWeedMatBlock> RED_WEED_MAT = BLOCKS.register("red_weed_mat",
            () -> new RedWeedMatBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_RED)
                    .instabreak()
                    .sound(SoundType.LILY_PAD)
                    .noOcclusion()
                    .pushReaction(PushReaction.DESTROY)));

    private WotwBlocks() {
    }

    public static Iterable<Block> all() {
        return BLOCKS.getEntries().stream().map(holder -> (Block) holder.get())::iterator;
    }

    static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
    }
}
