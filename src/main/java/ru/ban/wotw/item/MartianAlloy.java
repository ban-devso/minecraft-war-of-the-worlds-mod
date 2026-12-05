package ru.ban.wotw.item;

import java.util.EnumMap;
import java.util.List;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.SimpleTier;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import ru.ban.wotw.WotwItems;
import ru.ban.wotw.WotwMod;

/**
 * Марсианский сплав: между алмазом и незеритом. Инструменты — прочность 1800,
 * скорость 8,5, урон +3,5 (алмаз 1561/8/+3, незерит 2031/9/+4). Броня — защита как
 * у алмаза, стойкость 2,5 (алмаз 2, незерит 3), отбрасывание 5%.
 */
public final class MartianAlloy {
    private static final DeferredRegister<ArmorMaterial> MATERIALS =
            DeferredRegister.create(Registries.ARMOR_MATERIAL, WotwMod.MODID);

    public static final Tier TIER = new SimpleTier(BlockTags.INCORRECT_FOR_DIAMOND_TOOL, 1800, 8.5f, 3.5f, 14,
            () -> Ingredient.of(WotwItems.MARTIAN_ALLOY_INGOT.get()));

    /** Множитель прочности брони (алмаз 33, незерит 37). */
    public static final int ARMOR_DURABILITY = 35;

    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> ARMOR = MATERIALS.register("martian_alloy",
            () -> new ArmorMaterial(defense(), 14, SoundEvents.ARMOR_EQUIP_NETHERITE,
                    () -> Ingredient.of(WotwItems.MARTIAN_ALLOY_INGOT.get()),
                    List.of(new ArmorMaterial.Layer(WotwMod.id("martian_alloy"))), 2.5f, 0.05f));

    private MartianAlloy() {
    }

    private static EnumMap<ArmorItem.Type, Integer> defense() {
        EnumMap<ArmorItem.Type, Integer> map = new EnumMap<>(ArmorItem.Type.class);
        map.put(ArmorItem.Type.BOOTS, 3);
        map.put(ArmorItem.Type.LEGGINGS, 6);
        map.put(ArmorItem.Type.CHESTPLATE, 8);
        map.put(ArmorItem.Type.HELMET, 3);
        map.put(ArmorItem.Type.BODY, 11);
        return map;
    }

    public static Holder<ArmorMaterial> armor() {
        return ARMOR;
    }

    public static void register(IEventBus modBus) {
        MATERIALS.register(modBus);
    }
}
