package ru.ban.wotw.datagen;

import net.minecraft.data.PackOutput;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.client.model.generators.ItemModelProvider;
import net.minecraftforge.common.data.ExistingFileHelper;
import ru.ban.wotw.WotwItems;
import ru.ban.wotw.WotwMod;

final class WotwItemModelProvider extends ItemModelProvider {
    WotwItemModelProvider(PackOutput output, ExistingFileHelper existingFileHelper) {
        super(output, WotwMod.MODID, existingFileHelper);
    }

    @Override
    protected void registerModels() {
        spawnEgg(WotwItems.TRIPOD_SPAWN_EGG.get());
        spawnEgg(WotwItems.MARTIAN_SPAWN_EGG.get());
        basicItem(WotwItems.SMOKE_CANISTER.get());
        withExistingParent("red_weed", mcLoc("item/generated")).texture("layer0", modLoc("block/red_weed"));
        withExistingParent("red_weed_mat", mcLoc("item/generated")).texture("layer0", modLoc("block/red_weed_mat"));
        basicItem(WotwItems.FIELD_GUN.get());
        basicItem(WotwItems.HE_SHELL.get());
        basicItem(WotwItems.SHRAPNEL_SHELL.get());
        basicItem(WotwItems.JOINT_ASSEMBLY.get());
        basicItem(WotwItems.ARMOR_PLATE.get());
        basicItem(WotwItems.RAY_GENERATOR.get());
        basicItem(WotwItems.MARTIAN_ALLOY_SCRAP.get());
        basicItem(WotwItems.MARTIAN_ALLOY_INGOT.get());
        basicItem(WotwItems.MARTIAN_HELMET.get());
        basicItem(WotwItems.MARTIAN_CHESTPLATE.get());
        basicItem(WotwItems.MARTIAN_LEGGINGS.get());
        basicItem(WotwItems.MARTIAN_BOOTS.get());
        basicItem(WotwItems.LINK_TERMINAL.get());
        handheld(WotwItems.MARTIAN_SWORD.get());
        handheld(WotwItems.MARTIAN_PICKAXE.get());
        handheld(WotwItems.MARTIAN_AXE.get());
        handheld(WotwItems.MARTIAN_SHOVEL.get());
        handheld(WotwItems.MARTIAN_HOE.get());
        handheld(WotwItems.HAND_HEAT_RAY.get());
    }

    private void spawnEgg(Item item) {
        withExistingParent(name(item), mcLoc("item/template_spawn_egg"));
    }

    private void handheld(Item item) {
        withExistingParent(name(item), mcLoc("item/handheld")).texture("layer0", modLoc("item/" + name(item)));
    }

    private static String name(Item item) {
        return ForgeRegistries.ITEMS.getKey(item).getPath();
    }
}
