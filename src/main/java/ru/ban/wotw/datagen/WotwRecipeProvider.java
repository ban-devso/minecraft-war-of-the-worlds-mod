package ru.ban.wotw.datagen;

import java.util.concurrent.CompletableFuture;

import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.data.recipes.RecipeProvider;
import net.minecraft.data.recipes.ShapedRecipeBuilder;
import net.minecraft.data.recipes.SimpleCookingRecipeBuilder;
import net.minecraft.world.item.crafting.Ingredient;
import ru.ban.wotw.WotwMod;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Items;
import ru.ban.wotw.WotwItems;

final class WotwRecipeProvider extends RecipeProvider {
    /** Инструмент или броня по ванильной схеме: I — слиток сплава, S — палка. */
    private static void tool(RecipeOutput output, net.minecraft.world.level.ItemLike result, String... rows) {
        ShapedRecipeBuilder builder = ShapedRecipeBuilder.shaped(RecipeCategory.COMBAT, result);
        for (String row : rows) {
            builder.pattern(row);
        }
        builder.define('I', WotwItems.MARTIAN_ALLOY_INGOT.get());
        if (String.join("", rows).contains("S")) {
            builder.define('S', Items.STICK);
        }
        builder.unlockedBy("has_alloy", has(WotwItems.MARTIAN_ALLOY_INGOT.get())).save(output);
    }

    WotwRecipeProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
        super(output, registries);
    }

    @Override
    protected void buildRecipes(RecipeOutput output) {
        // Ствол из железных блоков, лафет из брёвен, колёса из досок
        ShapedRecipeBuilder.shaped(RecipeCategory.COMBAT, WotwItems.FIELD_GUN.get())
                .pattern("BBI")
                .pattern(" LL")
                .pattern("P P")
                .define('B', Items.IRON_BLOCK)
                .define('I', Items.IRON_INGOT)
                .define('L', ItemTags.LOGS)
                .define('P', ItemTags.PLANKS)
                .unlockedBy("has_iron_block", has(Items.IRON_BLOCK))
                .save(output);
        ShapedRecipeBuilder.shaped(RecipeCategory.COMBAT, WotwItems.HE_SHELL.get(), 2)
                .pattern("I")
                .pattern("T")
                .pattern("G")
                .define('I', Items.IRON_INGOT)
                .define('T', Items.TNT)
                .define('G', Items.GOLD_INGOT)
                .unlockedBy("has_tnt", has(Items.TNT))
                .save(output);
        ShapedRecipeBuilder.shaped(RecipeCategory.COMBAT, WotwItems.SHRAPNEL_SHELL.get(), 2)
                .pattern("NNN")
                .pattern("NPN")
                .pattern(" G ")
                .define('N', Items.IRON_NUGGET)
                .define('P', Items.GUNPOWDER)
                .define('G', Items.GOLD_INGOT)
                .unlockedBy("has_gunpowder", has(Items.GUNPOWDER))
                .save(output);
        // Марсианский сплав: обломки с разобранных машин переплавляются в слитки
        SimpleCookingRecipeBuilder.smelting(Ingredient.of(WotwItems.MARTIAN_ALLOY_SCRAP.get()), RecipeCategory.MISC,
                        WotwItems.MARTIAN_ALLOY_INGOT.get(), 1.0f, 200)
                .unlockedBy("has_scrap", has(WotwItems.MARTIAN_ALLOY_SCRAP.get()))
                .save(output, WotwMod.id("martian_alloy_ingot_from_smelting"));
        SimpleCookingRecipeBuilder.blasting(Ingredient.of(WotwItems.MARTIAN_ALLOY_SCRAP.get()), RecipeCategory.MISC,
                        WotwItems.MARTIAN_ALLOY_INGOT.get(), 1.0f, 100)
                .unlockedBy("has_scrap", has(WotwItems.MARTIAN_ALLOY_SCRAP.get()))
                .save(output, WotwMod.id("martian_alloy_ingot_from_blasting"));
        tool(output, WotwItems.MARTIAN_SWORD.get(), "I", "I", "S");
        tool(output, WotwItems.MARTIAN_PICKAXE.get(), "III", " S ", " S ");
        tool(output, WotwItems.MARTIAN_AXE.get(), "II", "IS", " S");
        tool(output, WotwItems.MARTIAN_SHOVEL.get(), "I", "S", "S");
        tool(output, WotwItems.MARTIAN_HOE.get(), "II", " S", " S");
        tool(output, WotwItems.MARTIAN_HELMET.get(), "III", "I I");
        tool(output, WotwItems.MARTIAN_CHESTPLATE.get(), "I I", "III", "III");
        tool(output, WotwItems.MARTIAN_LEGGINGS.get(), "III", "I I", "I I");
        tool(output, WotwItems.MARTIAN_BOOTS.get(), "I I", "I I");

        // Детали ремонта; ещё выпадают при разборке сбитых машин
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, WotwItems.JOINT_ASSEMBLY.get())
                .pattern(" P ")
                .pattern("IBI")
                .pattern(" P ")
                .define('P', Items.PISTON)
                .define('I', Items.IRON_INGOT)
                .define('B', Items.IRON_BLOCK)
                .unlockedBy("has_piston", has(Items.PISTON))
                .save(output);
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, WotwItems.ARMOR_PLATE.get())
                .pattern("III")
                .pattern("IOI")
                .pattern("III")
                .define('I', Items.IRON_INGOT)
                .define('O', Items.OBSIDIAN)
                .unlockedBy("has_obsidian", has(Items.OBSIDIAN))
                .save(output);
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, WotwItems.RAY_GENERATOR.get())
                .pattern("IGI")
                .pattern("RLR")
                .pattern("IGI")
                .define('I', Items.IRON_INGOT)
                .define('G', Items.GLASS)
                .define('R', Items.REDSTONE_BLOCK)
                .define('L', Items.GLOWSTONE)
                .unlockedBy("has_glowstone", has(Items.GLOWSTONE))
                .save(output);
    }
}
