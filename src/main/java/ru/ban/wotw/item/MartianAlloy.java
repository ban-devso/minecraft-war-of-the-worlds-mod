package ru.ban.wotw.item;

import java.util.EnumMap;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraftforge.common.ForgeTier;
import ru.ban.wotw.WotwItems;
import ru.ban.wotw.WotwMod;

/**
 * Марсианский сплав: между алмазом и незеритом. Инструменты — прочность 1800,
 * скорость 8,5, урон +3,5 (алмаз 1561/8/+3, незерит 2031/9/+4). Броня — защита как
 * у алмаза, стойкость 2,5 (алмаз 2, незерит 3), отбрасывание 5%.
 */
public final class MartianAlloy {
    /** Уровень добычи алмаза: всё, что берёт алмазная кирка. */
    private static final int DIAMOND_LEVEL = 3;
    private static final int ENCHANTABILITY = 14;

    public static final Tier TIER = new ForgeTier(DIAMOND_LEVEL, 1800, 8.5f, 3.5f, ENCHANTABILITY,
            BlockTags.NEEDS_DIAMOND_TOOL, () -> Ingredient.of(WotwItems.MARTIAN_ALLOY_INGOT.get()));

    /** Множитель прочности брони (алмаз 33, незерит 37). */
    public static final int ARMOR_DURABILITY = 35;

    public static final ArmorMaterial ARMOR = new Armor();

    private MartianAlloy() {
    }

    private static final class Armor implements ArmorMaterial {
        private static final EnumMap<ArmorItem.Type, Integer> DEFENSE = new EnumMap<>(ArmorItem.Type.class);
        private static final EnumMap<ArmorItem.Type, Integer> BASE_DURABILITY = new EnumMap<>(ArmorItem.Type.class);

        static {
            DEFENSE.put(ArmorItem.Type.BOOTS, 3);
            DEFENSE.put(ArmorItem.Type.LEGGINGS, 6);
            DEFENSE.put(ArmorItem.Type.CHESTPLATE, 8);
            DEFENSE.put(ArmorItem.Type.HELMET, 3);
            // Ванильные множители прочности по слотам
            BASE_DURABILITY.put(ArmorItem.Type.BOOTS, 13);
            BASE_DURABILITY.put(ArmorItem.Type.LEGGINGS, 15);
            BASE_DURABILITY.put(ArmorItem.Type.CHESTPLATE, 16);
            BASE_DURABILITY.put(ArmorItem.Type.HELMET, 11);
        }

        @Override
        public int getDurabilityForType(ArmorItem.Type type) {
            return BASE_DURABILITY.get(type) * ARMOR_DURABILITY;
        }

        @Override
        public int getDefenseForType(ArmorItem.Type type) {
            return DEFENSE.get(type);
        }

        @Override
        public int getEnchantmentValue() {
            return ENCHANTABILITY;
        }

        @Override
        public SoundEvent getEquipSound() {
            return SoundEvents.ARMOR_EQUIP_NETHERITE;
        }

        @Override
        public Ingredient getRepairIngredient() {
            return Ingredient.of(WotwItems.MARTIAN_ALLOY_INGOT.get());
        }

        /** Текстуры брони: wotw:textures/models/armor/martian_alloy_layer_1/2.png. */
        @Override
        public String getName() {
            return WotwMod.id("martian_alloy").toString();
        }

        @Override
        public float getToughness() {
            return 2.5f;
        }

        @Override
        public float getKnockbackResistance() {
            return 0.05f;
        }
    }
}
