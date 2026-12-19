package ru.ban.wotw.datagen;

import java.util.List;
import java.util.Set;

import net.minecraft.data.PackOutput;
import net.minecraft.data.loot.BlockLootSubProvider;
import net.minecraft.data.loot.LootTableProvider;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import ru.ban.wotw.WotwBlocks;

final class WotwLootProvider {
    private WotwLootProvider() {
    }

    static LootTableProvider create(PackOutput output) {
        return new LootTableProvider(output, Set.of(),
                List.of(new LootTableProvider.SubProviderEntry(Blocks::new, LootContextParamSets.BLOCK)));
    }

    private static final class Blocks extends BlockLootSubProvider {
        Blocks() {
            super(Set.of(), FeatureFlags.REGISTRY.allFlags());
        }

        @Override
        protected void generate() {
            dropSelf(WotwBlocks.BLACK_POWDER.get());
            dropSelf(WotwBlocks.RED_WEED.get());
            dropSelf(WotwBlocks.RED_WEED_MAT.get());
        }

        @Override
        protected Iterable<Block> getKnownBlocks() {
            return WotwBlocks.all();
        }
    }
}
