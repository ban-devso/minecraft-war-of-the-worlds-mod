package ru.ban.wotw.weapon;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import ru.ban.wotw.WotwMod;
import ru.ban.wotw.entity.TripodEntity;

/**
 * Из клетки не выйти по Shift: только вырваться прыжками или если машина отпустит.
 * Игрок в творческом режиме или наблюдатель выходит свободно. Пилот с выпущенной
 * камерой по Shift не выходит: Shift опускает камеру.
 */
@EventBusSubscriber(modid = WotwMod.MODID)
public final class CageEvents {
    private CageEvents() {
    }

    @SubscribeEvent
    static void onMount(EntityMountEvent event) {
        if (!event.isDismounting() || !(event.getEntityBeingMounted() instanceof TripodEntity tripod)) {
            return;
        }
        var passenger = event.getEntityMounting();
        boolean alive = !tripod.isRemoved() && tripod.isAlive() && !passenger.isRemoved() && passenger.isAlive();
        if (alive && tripod.isPilot(passenger) && tripod.probeState() != ProbeCamera.State.STOWED
                && !tripod.isDowned()) {
            event.setCanceled(true);
            return;
        }
        boolean free = !alive || tripod.grab().isReleasing(passenger) || tripod.isPilot(passenger)
                || TentacleGrab.isUntouchable(passenger);
        if (!free) {
            event.setCanceled(true);
        }
    }
}
