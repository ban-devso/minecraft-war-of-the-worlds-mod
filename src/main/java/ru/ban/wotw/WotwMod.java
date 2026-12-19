package ru.ban.wotw;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.minecraft.resources.ResourceLocation;
import ru.ban.wotw.network.WotwNetwork;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import ru.ban.wotw.config.WotwClientConfig;
import ru.ban.wotw.config.WotwConfig;

@Mod(WotwMod.MODID)
public final class WotwMod {
    public static final String MODID = "wotw";
    public static final Logger LOGGER = LogUtils.getLogger();

    public WotwMod() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        WotwBlocks.register(modBus);
        WotwItems.register(modBus);
        WotwEntities.register(modBus);
        WotwSounds.register(modBus);
        WotwParticles.register(modBus);
        WotwCreativeTabs.register(modBus);
        WotwNetwork.register(modBus);

        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, WotwConfig.SPEC);
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, WotwClientConfig.SPEC);
    }

    public static ResourceLocation id(String path) {
        return new ResourceLocation(MODID, path);
    }
}
