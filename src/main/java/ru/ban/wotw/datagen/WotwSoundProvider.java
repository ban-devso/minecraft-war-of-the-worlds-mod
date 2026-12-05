package ru.ban.wotw.datagen;

import java.util.function.Supplier;

import net.minecraft.data.PackOutput;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.common.data.ExistingFileHelper;
import net.neoforged.neoforge.common.data.SoundDefinition;
import net.neoforged.neoforge.common.data.SoundDefinitionsProvider;
import ru.ban.wotw.WotwMod;
import ru.ban.wotw.WotwSounds;

final class WotwSoundProvider extends SoundDefinitionsProvider {
    WotwSoundProvider(PackOutput output, ExistingFileHelper helper) {
        super(output, WotwMod.MODID, helper);
    }

    static String subtitle(Supplier<SoundEvent> event) {
        return "subtitles." + WotwMod.MODID + "." + event.get().getLocation().getPath();
    }

    @Override
    public void registerSounds() {
        variants(WotwSounds.TRIPOD_ULLA, "tripod/ulla", 3, WotwSounds.ULLA_RANGE, true);
        variants(WotwSounds.TRIPOD_DEATH, "tripod/ulla_death", 0, WotwSounds.ULLA_RANGE, true);
        variants(WotwSounds.TRIPOD_STEP, "tripod/step", 4, WotwSounds.STEP_RANGE, false);
        variants(WotwSounds.TRIPOD_STEAM, "tripod/steam", 3, WotwSounds.STEAM_RANGE, false);
        variants(WotwSounds.TRIPOD_HURT, "tripod/hurt", 2, WotwSounds.HURT_RANGE, false);
        variants(WotwSounds.TRIPOD_AMBIENT, "tripod/ambient", 2, WotwSounds.AMBIENT_RANGE, false);
        variants(WotwSounds.HEAT_RAY_CHARGE, "heat_ray/charge", 0, WotwSounds.HEAT_RAY_RANGE, false);
        variants(WotwSounds.FIELD_GUN_FIRE, "field_gun/fire", 2, WotwSounds.GUN_RANGE, false);
        variants(WotwSounds.FIELD_GUN_LOAD, "field_gun/load", 0, WotwSounds.GUN_LOAD_RANGE, false);
        variants(WotwSounds.HEAT_RAY_LOOP, "heat_ray/loop", 0, WotwSounds.HEAT_RAY_RANGE, false);
    }

    /** @param count число файлов name1..nameN; 0 — один файл без номера */
    private void variants(Supplier<SoundEvent> event, String name, int count, int range, boolean stream) {
        SoundDefinition definition = definition().subtitle(subtitle(event));
        for (int i = count == 0 ? 0 : 1; i <= count; i++) {
            String file = count == 0 ? name : name + i;
            definition.with(sound(ResourceLocation.fromNamespaceAndPath(WotwMod.MODID, file))
                    .attenuationDistance(range)
                    .stream(stream));
        }
        add(event, definition);
    }
}
