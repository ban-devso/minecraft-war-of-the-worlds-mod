package ru.ban.wotw.network;

import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;
import ru.ban.wotw.WotwMod;

public final class WotwNetwork {
    private static final String VERSION = "1";

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(WotwMod.id("main"),
            () -> VERSION, VERSION::equals, VERSION::equals);

    private WotwNetwork() {
    }

    public static void register(IEventBus modBus) {
        CHANNEL.messageBuilder(PilotInputPayload.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder(PilotInputPayload::encode)
                .decoder(PilotInputPayload::decode)
                .consumerMainThread(PilotInputPayload::handle)
                .add();
    }

    public static void sendToServer(Object message) {
        CHANNEL.sendToServer(message);
    }
}
