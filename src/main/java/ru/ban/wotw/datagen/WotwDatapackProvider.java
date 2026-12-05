package ru.ban.wotw.datagen;

import java.util.Set;
import java.util.concurrent.CompletableFuture;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistrySetBuilder;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.PackOutput;
import net.neoforged.neoforge.common.data.DatapackBuiltinEntriesProvider;
import ru.ban.wotw.WotwDamageTypes;
import ru.ban.wotw.WotwMod;

/** Записи динамических реестров: типы урона. */
final class WotwDatapackProvider extends DatapackBuiltinEntriesProvider {
    static final RegistrySetBuilder BUILDER = new RegistrySetBuilder()
            .add(Registries.DAMAGE_TYPE, WotwDamageTypes::bootstrap);

    WotwDatapackProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
        super(output, registries, BUILDER, Set.of(WotwMod.MODID));
    }
}
