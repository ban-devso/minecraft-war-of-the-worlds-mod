package ru.ban.wotw.network;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class WotwNetwork {
    private static final String VERSION = "1";

    private WotwNetwork() {
    }

    public static void register(IEventBus modBus) {
        modBus.addListener(WotwNetwork::onRegister);
    }

    private static void onRegister(RegisterPayloadHandlersEvent event) {
        event.registrar(VERSION).playToServer(PilotInputPayload.TYPE, PilotInputPayload.CODEC,
                PilotInputPayload::handle);
    }
}
