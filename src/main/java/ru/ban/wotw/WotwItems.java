package ru.ban.wotw;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import ru.ban.wotw.item.FieldGunItem;
import ru.ban.wotw.item.RepairPartItem;
import ru.ban.wotw.item.ShellItem;
import net.minecraft.world.item.PlaceOnWaterBlockItem;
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

    public static final DeferredItem<DeferredSpawnEggItem> MARTIAN_SPAWN_EGG = ITEMS.registerItem(
            "martian_spawn_egg",
            props -> new DeferredSpawnEggItem(WotwEntities.MARTIAN, 0x76706A, 0x2A201C, props),
            new Item.Properties());

    public static final DeferredItem<BlockItem> BLACK_POWDER = ITEMS.registerSimpleBlockItem(WotwBlocks.BLACK_POWDER);
    public static final DeferredItem<BlockItem> RED_WEED = ITEMS.registerSimpleBlockItem(WotwBlocks.RED_WEED);
    public static final DeferredItem<PlaceOnWaterBlockItem> RED_WEED_MAT = ITEMS.registerItem("red_weed_mat",
            props -> new PlaceOnWaterBlockItem(WotwBlocks.RED_WEED_MAT.get(), props), new Item.Properties());

    /** Снаряд чёрного дыма; игроку не выдаётся, нужен для рендера летящей канистры. */
    public static final DeferredItem<Item> SMOKE_CANISTER = ITEMS.registerSimpleItem("smoke_canister");

    public static final DeferredItem<FieldGunItem> FIELD_GUN = ITEMS.registerItem("field_gun", FieldGunItem::new,
            new Item.Properties().stacksTo(1));

    public static final DeferredItem<ShellItem> HE_SHELL = ITEMS.registerItem("he_shell",
            props -> new ShellItem(ShellItem.Kind.HIGH_EXPLOSIVE, props), new Item.Properties().stacksTo(16));

    public static final DeferredItem<ShellItem> SHRAPNEL_SHELL = ITEMS.registerItem("shrapnel_shell",
            props -> new ShellItem(ShellItem.Kind.SHRAPNEL, props), new Item.Properties().stacksTo(16));

    public static final DeferredItem<RepairPartItem> JOINT_ASSEMBLY = ITEMS.registerItem("joint_assembly",
            props -> new RepairPartItem(RepairPartItem.Subsystem.LEG, props), new Item.Properties().stacksTo(16));

    public static final DeferredItem<RepairPartItem> ARMOR_PLATE = ITEMS.registerItem("armor_plate",
            props -> new RepairPartItem(RepairPartItem.Subsystem.HULL, props), new Item.Properties().stacksTo(16));

    public static final DeferredItem<RepairPartItem> RAY_GENERATOR = ITEMS.registerItem("ray_generator",
            props -> new RepairPartItem(RepairPartItem.Subsystem.HEAT_RAY, props), new Item.Properties().stacksTo(4));

    private WotwItems() {
    }

    static void register(IEventBus modBus) {
        ITEMS.register(modBus);
    }
}
