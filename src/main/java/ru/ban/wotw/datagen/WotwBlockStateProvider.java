package ru.ban.wotw.datagen;

import net.minecraft.data.PackOutput;
import net.neoforged.neoforge.client.model.generators.BlockStateProvider;
import net.neoforged.neoforge.client.model.generators.ConfiguredModel;
import net.neoforged.neoforge.client.model.generators.ModelFile;
import net.neoforged.neoforge.common.data.ExistingFileHelper;
import ru.ban.wotw.WotwBlocks;
import ru.ban.wotw.WotwMod;
import ru.ban.wotw.world.RedWeed;

final class WotwBlockStateProvider extends BlockStateProvider {
    WotwBlockStateProvider(PackOutput output, ExistingFileHelper existingFileHelper) {
        super(output, WotwMod.MODID, existingFileHelper);
    }

    @Override
    protected void registerStatesAndModels() {
        ModelFile powder = models().carpet("black_powder", modLoc("block/black_powder"));
        simpleBlockWithItem(WotwBlocks.BLACK_POWDER.get(), powder);
        ModelFile weed = models().cross("red_weed", modLoc("block/red_weed")).renderType("cutout");
        ModelFile weedBleached = models().cross("red_weed_bleached", modLoc("block/red_weed_bleached"))
                .renderType("cutout");
        getVariantBuilder(WotwBlocks.RED_WEED.get()).forAllStates(state -> ConfiguredModel.builder()
                .modelFile(state.getValue(RedWeed.BLEACHED) ? weedBleached : weed).build());
        ModelFile mat = mat("red_weed_mat");
        ModelFile matBleached = mat("red_weed_mat_bleached");
        getVariantBuilder(WotwBlocks.RED_WEED_MAT.get()).forAllStates(state -> ConfiguredModel.builder()
                .modelFile(state.getValue(RedWeed.BLEACHED) ? matBleached : mat).build());
    }

    private ModelFile mat(String name) {
        return models().withExistingParent(name, mcLoc("block/lily_pad"))
                .texture("texture", modLoc("block/" + name)).texture("particle", modLoc("block/" + name))
                .renderType("cutout");
    }
}
