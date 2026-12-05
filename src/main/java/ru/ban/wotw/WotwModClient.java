package ru.ban.wotw;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import ru.ban.wotw.client.FieldGunHud;
import ru.ban.wotw.client.PilotClient;
import ru.ban.wotw.client.PilotHud;
import ru.ban.wotw.client.TripodHealthHud;
import ru.ban.wotw.client.model.MeshAsset;
import ru.ban.wotw.client.particle.BlackSmokeParticle;
import ru.ban.wotw.client.particle.SteamParticle;
import ru.ban.wotw.client.renderer.CylinderRenderer;
import ru.ban.wotw.client.renderer.FieldGunRenderer;
import ru.ban.wotw.client.renderer.MartianRenderer;
import ru.ban.wotw.client.renderer.TripodRenderer;
import ru.ban.wotw.config.WotwClientConfig;

@Mod(value = WotwMod.MODID, dist = Dist.CLIENT)
@EventBusSubscriber(modid = WotwMod.MODID, value = Dist.CLIENT)
public final class WotwModClient {
    public WotwModClient(ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, WotwClientConfig.SPEC);
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }

    @SubscribeEvent
    static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(WotwEntities.TRIPOD.get(), TripodRenderer::new);
        event.registerEntityRenderer(WotwEntities.SMOKE_CANISTER.get(), ThrownItemRenderer::new);
        event.registerEntityRenderer(WotwEntities.FIELD_GUN.get(), FieldGunRenderer::new);
        event.registerEntityRenderer(WotwEntities.SHELL.get(), ThrownItemRenderer::new);
        event.registerEntityRenderer(WotwEntities.CYLINDER.get(), CylinderRenderer::new);
        event.registerEntityRenderer(WotwEntities.MARTIAN.get(), MartianRenderer::new);
    }

    @SubscribeEvent
    static void onRegisterReloadListeners(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(MeshAsset.RELOAD);
    }

    @SubscribeEvent
    static void onRegisterKeys(RegisterKeyMappingsEvent event) {
        PilotClient.registerKeys(event);
    }

    @SubscribeEvent
    static void onRegisterGuiLayers(RegisterGuiLayersEvent event) {
        TripodHealthHud.register(event);
        FieldGunHud.register(event);
        PilotHud.register(event);
    }

    @SubscribeEvent
    static void onRegisterParticles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(WotwParticles.BLACK_SMOKE.get(), BlackSmokeParticle.Provider::new);
        event.registerSpriteSet(WotwParticles.STEAM.get(), SteamParticle.Provider::new);
    }
}
