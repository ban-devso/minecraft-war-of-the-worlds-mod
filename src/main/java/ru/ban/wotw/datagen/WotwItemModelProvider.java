package ru.ban.wotw.datagen;

import net.minecraft.data.PackOutput;
import net.neoforged.neoforge.client.model.generators.ItemModelProvider;
import net.neoforged.neoforge.common.data.ExistingFileHelper;
import ru.ban.wotw.WotwItems;
import ru.ban.wotw.WotwMod;

final class WotwItemModelProvider extends ItemModelProvider {
    WotwItemModelProvider(PackOutput output, ExistingFileHelper existingFileHelper) {
        super(output, WotwMod.MODID, existingFileHelper);
    }

    @Override
    protected void registerModels() {
        spawnEggItem(WotwItems.TRIPOD_SPAWN_EGG.get());
        spawnEggItem(WotwItems.MARTIAN_SPAWN_EGG.get());
        basicItem(WotwItems.SMOKE_CANISTER.get());
        basicItem(WotwItems.FIELD_GUN.get());
        basicItem(WotwItems.HE_SHELL.get());
        basicItem(WotwItems.SHRAPNEL_SHELL.get());
        basicItem(WotwItems.JOINT_ASSEMBLY.get());
        basicItem(WotwItems.ARMOR_PLATE.get());
        basicItem(WotwItems.RAY_GENERATOR.get());
    }
}
