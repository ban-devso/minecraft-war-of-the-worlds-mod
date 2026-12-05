package ru.ban.wotw.datagen;

import java.util.concurrent.CompletableFuture;

import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.tags.BlockTags;
import net.neoforged.neoforge.common.data.BlockTagsProvider;
import net.neoforged.neoforge.common.data.ExistingFileHelper;
import ru.ban.wotw.WotwBlocks;
import ru.ban.wotw.WotwMod;

final class WotwBlockTagsProvider extends BlockTagsProvider {
    WotwBlockTagsProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> registries,
                          ExistingFileHelper existingFileHelper) {
        super(output, registries, WotwMod.MODID, existingFileHelper);
    }

    @Override
    protected void addTags(HolderLookup.Provider registries) {
        tag(BlockTags.MINEABLE_WITH_SHOVEL).add(WotwBlocks.BLACK_POWDER.get());
    }
}
