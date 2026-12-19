package ru.ban.wotw.network;

import java.util.function.Supplier;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
import ru.ban.wotw.entity.TripodEntity;

/** Кнопки пилота (огонь, клетка) и выбранное оружие; клиент шлёт каждый тик, пока управляет машиной. */
public record PilotInputPayload(short buttons, byte weapon) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeShort(buttons);
        buf.writeByte(weapon);
    }

    public static PilotInputPayload decode(FriendlyByteBuf buf) {
        return new PilotInputPayload(buf.readShort(), buf.readByte());
    }

    /** Сервер, главный поток: принимается только от пилота этой машины. */
    public static void handle(PilotInputPayload payload, Supplier<NetworkEvent.Context> context) {
        ServerPlayer player = context.get().getSender();
        if (player != null && player.getVehicle() instanceof TripodEntity tripod && tripod.isPilot(player)) {
            tripod.pilotControls().receive(payload.buttons() & 0xFFFF, payload.weapon());
        }
    }
}
