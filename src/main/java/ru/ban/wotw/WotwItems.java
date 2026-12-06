package ru.ban.wotw;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.SwordItem;
import ru.ban.wotw.item.FieldGunItem;
import ru.ban.wotw.item.HandHeatRayItem;
import ru.ban.wotw.item.LinkTerminalItem;
import ru.ban.wotw.item.MartianAlloy;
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
            props -> new DeferredSpawnEggItem(WotwEntities.MARTIAN, 0xB8AC8A, 0x4A1810, props),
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

    public static final DeferredItem<Item> MARTIAN_ALLOY_SCRAP = ITEMS.registerSimpleItem("martian_alloy_scrap");
    public static final DeferredItem<Item> MARTIAN_ALLOY_INGOT = ITEMS.registerItem("martian_alloy_ingot",
            Item::new, new Item.Properties().fireResistant());

    public static final DeferredItem<SwordItem> MARTIAN_SWORD = ITEMS.registerItem("martian_alloy_sword",
            props -> new SwordItem(MartianAlloy.TIER, props.attributes(
                    SwordItem.createAttributes(MartianAlloy.TIER, 3, -2.4f))), new Item.Properties().fireResistant());
    public static final DeferredItem<PickaxeItem> MARTIAN_PICKAXE = ITEMS.registerItem("martian_alloy_pickaxe",
            props -> new PickaxeItem(MartianAlloy.TIER, props.attributes(
                    DiggerItem.createAttributes(MartianAlloy.TIER, 1.0f, -2.8f))), new Item.Properties().fireResistant());
    public static final DeferredItem<AxeItem> MARTIAN_AXE = ITEMS.registerItem("martian_alloy_axe",
            props -> new AxeItem(MartianAlloy.TIER, props.attributes(
                    DiggerItem.createAttributes(MartianAlloy.TIER, 5.0f, -3.0f))), new Item.Properties().fireResistant());
    public static final DeferredItem<ShovelItem> MARTIAN_SHOVEL = ITEMS.registerItem("martian_alloy_shovel",
            props -> new ShovelItem(MartianAlloy.TIER, props.attributes(
                    DiggerItem.createAttributes(MartianAlloy.TIER, 1.5f, -3.0f))), new Item.Properties().fireResistant());
    public static final DeferredItem<HoeItem> MARTIAN_HOE = ITEMS.registerItem("martian_alloy_hoe",
            props -> new HoeItem(MartianAlloy.TIER, props.attributes(
                    DiggerItem.createAttributes(MartianAlloy.TIER, -3.5f, 0.0f))), new Item.Properties().fireResistant());

    public static final DeferredItem<ArmorItem> MARTIAN_HELMET = armor("martian_alloy_helmet", ArmorItem.Type.HELMET);
    public static final DeferredItem<ArmorItem> MARTIAN_CHESTPLATE =
            armor("martian_alloy_chestplate", ArmorItem.Type.CHESTPLATE);
    public static final DeferredItem<ArmorItem> MARTIAN_LEGGINGS =
            armor("martian_alloy_leggings", ArmorItem.Type.LEGGINGS);
    public static final DeferredItem<ArmorItem> MARTIAN_BOOTS = armor("martian_alloy_boots", ArmorItem.Type.BOOTS);

    /** Ручной тепловой луч — трофей из разобранной машины. */
    public static final DeferredItem<HandHeatRayItem> HAND_HEAT_RAY = ITEMS.registerItem("hand_heat_ray",
            HandHeatRayItem::new, new Item.Properties().durability(600).fireResistant());

    public static final DeferredItem<LinkTerminalItem> LINK_TERMINAL = ITEMS.registerItem("link_terminal",
            LinkTerminalItem::new, new Item.Properties().stacksTo(1));

    private static DeferredItem<ArmorItem> armor(String name, ArmorItem.Type type) {
        return ITEMS.registerItem(name, props -> new ArmorItem(MartianAlloy.ARMOR, type, props),
                new Item.Properties().durability(type.getDurability(MartianAlloy.ARMOR_DURABILITY)).fireResistant());
    }

    private WotwItems() {
    }

    static void register(IEventBus modBus) {
        ITEMS.register(modBus);
    }
}
