package ru.ban.wotw;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.AxeItem;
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
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.registries.RegistryObject;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import java.util.function.Function;
import java.util.function.Supplier;

public final class WotwItems {
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, WotwMod.MODID);

    private static final int HULL_SILVER = 0xC4C7CC;
    private static final int HOOD_BRASS = 0xB5893A;

    public static final RegistryObject<ForgeSpawnEggItem> TRIPOD_SPAWN_EGG = item(
            "tripod_spawn_egg",
            props -> new ForgeSpawnEggItem(WotwEntities.TRIPOD, HULL_SILVER, HOOD_BRASS, props),
            new Item.Properties());

    public static final RegistryObject<ForgeSpawnEggItem> MARTIAN_SPAWN_EGG = item(
            "martian_spawn_egg",
            props -> new ForgeSpawnEggItem(WotwEntities.MARTIAN, 0xB8AC8A, 0x4A1810, props),
            new Item.Properties());

    public static final RegistryObject<BlockItem> BLACK_POWDER = blockItem("black_powder", WotwBlocks.BLACK_POWDER);
    public static final RegistryObject<BlockItem> RED_WEED = blockItem("red_weed", WotwBlocks.RED_WEED);
    public static final RegistryObject<PlaceOnWaterBlockItem> RED_WEED_MAT = item("red_weed_mat",
            props -> new PlaceOnWaterBlockItem(WotwBlocks.RED_WEED_MAT.get(), props), new Item.Properties());

    /** Снаряд чёрного дыма; игроку не выдаётся, нужен для рендера летящей канистры. */
    public static final RegistryObject<Item> SMOKE_CANISTER =
            item("smoke_canister", Item::new, new Item.Properties());

    public static final RegistryObject<FieldGunItem> FIELD_GUN = item("field_gun", FieldGunItem::new,
            new Item.Properties().stacksTo(1));

    public static final RegistryObject<ShellItem> HE_SHELL = item("he_shell",
            props -> new ShellItem(ShellItem.Kind.HIGH_EXPLOSIVE, props), new Item.Properties().stacksTo(16));

    public static final RegistryObject<ShellItem> SHRAPNEL_SHELL = item("shrapnel_shell",
            props -> new ShellItem(ShellItem.Kind.SHRAPNEL, props), new Item.Properties().stacksTo(16));

    public static final RegistryObject<RepairPartItem> JOINT_ASSEMBLY = item("joint_assembly",
            props -> new RepairPartItem(RepairPartItem.Subsystem.LEG, props), new Item.Properties().stacksTo(16));

    public static final RegistryObject<RepairPartItem> ARMOR_PLATE = item("armor_plate",
            props -> new RepairPartItem(RepairPartItem.Subsystem.HULL, props), new Item.Properties().stacksTo(16));

    public static final RegistryObject<RepairPartItem> RAY_GENERATOR = item("ray_generator",
            props -> new RepairPartItem(RepairPartItem.Subsystem.HEAT_RAY, props), new Item.Properties().stacksTo(4));

    public static final RegistryObject<Item> MARTIAN_ALLOY_SCRAP =
            item("martian_alloy_scrap", Item::new, new Item.Properties());
    public static final RegistryObject<Item> MARTIAN_ALLOY_INGOT = item("martian_alloy_ingot",
            Item::new, new Item.Properties().fireResistant());

    public static final RegistryObject<SwordItem> MARTIAN_SWORD = item("martian_alloy_sword",
            props -> new SwordItem(MartianAlloy.TIER, 3, -2.4f, props), new Item.Properties().fireResistant());
    public static final RegistryObject<PickaxeItem> MARTIAN_PICKAXE = item("martian_alloy_pickaxe",
            props -> new PickaxeItem(MartianAlloy.TIER, 1, -2.8f, props), new Item.Properties().fireResistant());
    public static final RegistryObject<AxeItem> MARTIAN_AXE = item("martian_alloy_axe",
            props -> new AxeItem(MartianAlloy.TIER, 5.0f, -3.0f, props), new Item.Properties().fireResistant());
    public static final RegistryObject<ShovelItem> MARTIAN_SHOVEL = item("martian_alloy_shovel",
            props -> new ShovelItem(MartianAlloy.TIER, 1.5f, -3.0f, props), new Item.Properties().fireResistant());
    public static final RegistryObject<HoeItem> MARTIAN_HOE = item("martian_alloy_hoe",
            props -> new HoeItem(MartianAlloy.TIER, -3, 0.0f, props), new Item.Properties().fireResistant());

    public static final RegistryObject<ArmorItem> MARTIAN_HELMET = armor("martian_alloy_helmet", ArmorItem.Type.HELMET);
    public static final RegistryObject<ArmorItem> MARTIAN_CHESTPLATE =
            armor("martian_alloy_chestplate", ArmorItem.Type.CHESTPLATE);
    public static final RegistryObject<ArmorItem> MARTIAN_LEGGINGS =
            armor("martian_alloy_leggings", ArmorItem.Type.LEGGINGS);
    public static final RegistryObject<ArmorItem> MARTIAN_BOOTS = armor("martian_alloy_boots", ArmorItem.Type.BOOTS);

    /** Ручной тепловой луч — трофей из разобранной машины. */
    public static final RegistryObject<HandHeatRayItem> HAND_HEAT_RAY = item("hand_heat_ray",
            HandHeatRayItem::new, new Item.Properties().durability(600).fireResistant());

    public static final RegistryObject<LinkTerminalItem> LINK_TERMINAL = item("link_terminal",
            LinkTerminalItem::new, new Item.Properties().stacksTo(1));

    private static RegistryObject<ArmorItem> armor(String name, ArmorItem.Type type) {
        return item(name, props -> new ArmorItem(MartianAlloy.ARMOR, type, props),
                new Item.Properties().fireResistant());
    }

    private static <T extends Item> RegistryObject<T> item(String name, Function<Item.Properties, T> factory,
                                                          Item.Properties props) {
        return ITEMS.register(name, () -> factory.apply(props));
    }

    private static RegistryObject<BlockItem> blockItem(String name, Supplier<? extends Block> block) {
        return ITEMS.register(name, () -> new BlockItem(block.get(), new Item.Properties()));
    }

    private WotwItems() {
    }

    static void register(IEventBus modBus) {
        ITEMS.register(modBus);
    }
}
