package ru.ban.wotw.datagen;

import net.minecraft.data.PackOutput;
import net.neoforged.neoforge.client.model.generators.BlockStateProvider;
import net.neoforged.neoforge.client.model.generators.ModelFile;
import net.neoforged.neoforge.common.data.ExistingFileHelper;
import ru.ban.wotw.WotwBlocks;
import ru.ban.wotw.WotwMod;

final class WotwBlockStateProvider extends BlockStateProvider {
    WotwBlockStateProvider(PackOutput output, ExistingFileHelper existingFileHelper) {
        super(output, WotwMod.MODID, existingFileHelper);
    }

    @Override
    protected void registerStatesAndModels() {
        ModelFile powder = models().carpet("black_powder", modLoc("block/black_powder"));
        simpleBlockWithItem(WotwBlocks.BLACK_POWDER.get(), powder);
        simpleBlock(WotwBlocks.RED_WEED.get(), models().cross("red_weed", modLoc("block/red_weed")).renderType("cutout"));
        simpleBlock(WotwBlocks.RED_WEED_MAT.get(), models().withExistingParent("red_weed_mat", mcLoc("block/lily_pad"))
                .texture("texture", modLoc("block/red_weed_mat")).texture("particle", modLoc("block/red_weed_mat"))
                .renderType("cutout"));
    }
}
