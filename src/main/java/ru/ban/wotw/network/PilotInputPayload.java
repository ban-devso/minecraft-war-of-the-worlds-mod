package ru.ban.wotw.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import ru.ban.wotw.WotwMod;
import ru.ban.wotw.entity.TripodEntity;

/** Кнопки пилота (огонь, клетка) и выбранное оружие; клиент шлёт каждый тик, пока управляет машиной. */
public record PilotInputPayload(short buttons, byte weapon) implements CustomPacketPayload {
    public static final Type<PilotInputPayload> TYPE = new Type<>(WotwMod.id("pilot_input"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PilotInputPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.SHORT, PilotInputPayload::buttons,
            ByteBufCodecs.BYTE, PilotInputPayload::weapon,
            PilotInputPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /** Сервер, главный поток: принимается только от пилота этой машины. */
    public static void handle(PilotInputPayload payload, IPayloadContext context) {
        if (context.player().getVehicle() instanceof TripodEntity tripod && tripod.isPilot(context.player())) {
            tripod.pilotControls().receive(payload.buttons() & 0xFFFF, payload.weapon());
        }
    }
}
