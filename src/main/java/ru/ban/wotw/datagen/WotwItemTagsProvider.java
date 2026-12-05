package ru.ban.wotw.datagen;

import java.util.concurrent.CompletableFuture;

import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.data.tags.ItemTagsProvider;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.common.data.ExistingFileHelper;
import ru.ban.wotw.WotwItems;
import ru.ban.wotw.WotwMod;

/** Ванильные теги инструментов и брони — от них зависят зачарования и починка на наковальне. */
final class WotwItemTagsProvider extends ItemTagsProvider {
    WotwItemTagsProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> registries,
                         CompletableFuture<TagLookup<Block>> blockTags, ExistingFileHelper helper) {
        super(output, registries, blockTags, WotwMod.MODID, helper);
    }

    @Override
    protected void addTags(HolderLookup.Provider provider) {
        tag(ItemTags.SWORDS).add(WotwItems.MARTIAN_SWORD.get());
        tag(ItemTags.PICKAXES).add(WotwItems.MARTIAN_PICKAXE.get());
        tag(ItemTags.AXES).add(WotwItems.MARTIAN_AXE.get());
        tag(ItemTags.SHOVELS).add(WotwItems.MARTIAN_SHOVEL.get());
        tag(ItemTags.HOES).add(WotwItems.MARTIAN_HOE.get());
        tag(ItemTags.HEAD_ARMOR).add(WotwItems.MARTIAN_HELMET.get());
        tag(ItemTags.CHEST_ARMOR).add(WotwItems.MARTIAN_CHESTPLATE.get());
        tag(ItemTags.LEG_ARMOR).add(WotwItems.MARTIAN_LEGGINGS.get());
        tag(ItemTags.FOOT_ARMOR).add(WotwItems.MARTIAN_BOOTS.get());
    }
}
