package ru.ban.wotw;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.minecraft.resources.ResourceLocation;
import ru.ban.wotw.item.MartianAlloy;
import ru.ban.wotw.network.WotwNetwork;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import ru.ban.wotw.config.WotwConfig;

@Mod(WotwMod.MODID)
public final class WotwMod {
    public static final String MODID = "wotw";
    public static final Logger LOGGER = LogUtils.getLogger();

    public WotwMod(IEventBus modBus, ModContainer container) {
        WotwBlocks.register(modBus);
        WotwItems.register(modBus);
        MartianAlloy.register(modBus);
        WotwEntities.register(modBus);
        WotwSounds.register(modBus);
        WotwParticles.register(modBus);
        WotwCreativeTabs.register(modBus);
        WotwNetwork.register(modBus);

        container.registerConfig(ModConfig.Type.COMMON, WotwConfig.SPEC);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
