package ru.ban.wotw;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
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

@EventBusSubscriber(modid = WotwMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class WotwModClient {
    private WotwModClient() {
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
    static void onRegisterGuiOverlays(RegisterGuiOverlaysEvent event) {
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
