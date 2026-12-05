package ru.ban.wotw;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class WotwItems {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(WotwMod.MODID);

    private static final int HULL_SILVER = 0xC4C7CC;
    private static final int HOOD_BRASS = 0xB5893A;

    public static final DeferredItem<DeferredSpawnEggItem> TRIPOD_SPAWN_EGG = ITEMS.registerItem(
            "tripod_spawn_egg",
            props -> new DeferredSpawnEggItem(WotwEntities.TRIPOD, HULL_SILVER, HOOD_BRASS, props),
            new Item.Properties());

    public static final DeferredItem<BlockItem> BLACK_POWDER = ITEMS.registerSimpleBlockItem(WotwBlocks.BLACK_POWDER);

    /** Снаряд чёрного дыма; игроку не выдаётся, нужен для рендера летящей канистры. */
    public static final DeferredItem<Item> SMOKE_CANISTER = ITEMS.registerSimpleItem("smoke_canister");

    private WotwItems() {
    }

    static void register(IEventBus modBus) {
        ITEMS.register(modBus);
    }
}
