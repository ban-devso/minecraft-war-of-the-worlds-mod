package ru.ban.wotw;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class WotwCreativeTabs {
    public static final String TITLE_KEY = "itemGroup." + WotwMod.MODID;

    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, WotwMod.MODID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN = TABS.register("main",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable(TITLE_KEY))
                    .withTabsBefore(CreativeModeTabs.SPAWN_EGGS)
                    .icon(() -> WotwItems.TRIPOD_SPAWN_EGG.get().getDefaultInstance())
                    .displayItems((params, output) -> {
                        output.accept(WotwItems.TRIPOD_SPAWN_EGG.get());
                        output.accept(WotwItems.MARTIAN_SPAWN_EGG.get());
                        output.accept(WotwItems.BLACK_POWDER.get());
                        output.accept(WotwItems.RED_WEED.get());
                        output.accept(WotwItems.RED_WEED_MAT.get());
                        output.accept(WotwItems.FIELD_GUN.get());
                        output.accept(WotwItems.HE_SHELL.get());
                        output.accept(WotwItems.SHRAPNEL_SHELL.get());
                        output.accept(WotwItems.JOINT_ASSEMBLY.get());
                        output.accept(WotwItems.ARMOR_PLATE.get());
                        output.accept(WotwItems.RAY_GENERATOR.get());
                        output.accept(WotwItems.MARTIAN_ALLOY_SCRAP.get());
                        output.accept(WotwItems.MARTIAN_ALLOY_INGOT.get());
                        output.accept(WotwItems.MARTIAN_SWORD.get());
                        output.accept(WotwItems.MARTIAN_PICKAXE.get());
                        output.accept(WotwItems.MARTIAN_AXE.get());
                        output.accept(WotwItems.MARTIAN_SHOVEL.get());
                        output.accept(WotwItems.MARTIAN_HOE.get());
                        output.accept(WotwItems.MARTIAN_HELMET.get());
                        output.accept(WotwItems.MARTIAN_CHESTPLATE.get());
                        output.accept(WotwItems.MARTIAN_LEGGINGS.get());
                        output.accept(WotwItems.MARTIAN_BOOTS.get());
                        output.accept(WotwItems.HAND_HEAT_RAY.get());
                        output.accept(WotwItems.LINK_TERMINAL.get());
                    })
                    .build());

    private WotwCreativeTabs() {
    }

    static void register(IEventBus modBus) {
        TABS.register(modBus);
        modBus.addListener(WotwCreativeTabs::onBuildContents);
    }

    private static void onBuildContents(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
            event.accept(WotwItems.TRIPOD_SPAWN_EGG);
        }
    }
}
