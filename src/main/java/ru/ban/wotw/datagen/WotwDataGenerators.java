package ru.ban.wotw.datagen;

import net.minecraft.data.DataGenerator;
import net.minecraft.data.PackOutput;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.data.event.GatherDataEvent;
import ru.ban.wotw.WotwMod;

@EventBusSubscriber(modid = WotwMod.MODID)
public final class WotwDataGenerators {
    private WotwDataGenerators() {
    }

    @SubscribeEvent
    static void onGatherData(GatherDataEvent event) {
        DataGenerator generator = event.getGenerator();
        PackOutput output = generator.getPackOutput();
        boolean client = event.includeClient();

        generator.addProvider(client, new WotwLanguageProvider(output, WotwLanguageProvider.EN_US));
        generator.addProvider(client, new WotwLanguageProvider(output, WotwLanguageProvider.RU_RU));
        generator.addProvider(client, new WotwItemModelProvider(output, event.getExistingFileHelper()));
        generator.addProvider(client, new WotwBlockStateProvider(output, event.getExistingFileHelper()));
        generator.addProvider(client, new WotwParticleProvider(output, event.getExistingFileHelper()));
        generator.addProvider(client, new WotwSoundProvider(output, event.getExistingFileHelper()));
        generator.addProvider(event.includeServer(), new WotwDatapackProvider(output, event.getLookupProvider()));
        generator.addProvider(event.includeServer(), new WotwRecipeProvider(output, event.getLookupProvider()));
        generator.addProvider(event.includeServer(), WotwLootProvider.create(output, event.getLookupProvider()));
        WotwBlockTagsProvider blockTags = generator.addProvider(event.includeServer(),
                new WotwBlockTagsProvider(output, event.getLookupProvider(), event.getExistingFileHelper()));
        generator.addProvider(event.includeServer(), new WotwItemTagsProvider(output, event.getLookupProvider(),
                blockTags.contentsGetter(), event.getExistingFileHelper()));
    }
}
