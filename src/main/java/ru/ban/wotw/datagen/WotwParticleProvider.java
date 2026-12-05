package ru.ban.wotw.datagen;

import net.minecraft.data.PackOutput;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.data.ExistingFileHelper;
import net.neoforged.neoforge.common.data.ParticleDescriptionProvider;
import ru.ban.wotw.WotwParticles;

final class WotwParticleProvider extends ParticleDescriptionProvider {
    private static final int GENERIC_FRAMES = 8;

    WotwParticleProvider(PackOutput output, ExistingFileHelper existingFileHelper) {
        super(output, existingFileHelper);
    }

    @Override
    protected void addDescriptions() {
        // Ванильные кадры дыма в обратном порядке: клуб рассеивается
        spriteSet(WotwParticles.BLACK_SMOKE.get(), ResourceLocation.withDefaultNamespace("generic"), GENERIC_FRAMES, true);
        spriteSet(WotwParticles.STEAM.get(), ResourceLocation.withDefaultNamespace("generic"), GENERIC_FRAMES, true);
    }
}
