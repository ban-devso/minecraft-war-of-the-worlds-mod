package ru.ban.wotw.weapon;

import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.event.entity.EntityMountEvent;
import ru.ban.wotw.WotwMod;
import ru.ban.wotw.entity.TripodEntity;

/**
 * Из клетки не выйти по Shift: только вырваться прыжками или если машина отпустит.
 * Игрок в творческом режиме или наблюдатель выходит свободно. Пилот с выпущенной
 * камерой или ручным щупальцем по Shift не выходит: Shift опускает кончик.
 */
@EventBusSubscriber(modid = WotwMod.MODID)
public final class CageEvents {
    private CageEvents() {
    }

    @SubscribeEvent
    static void onMount(EntityMountEvent event) {
        // Решает только сервер: клиент при обновлении пассажиров снимает и сажает всех заново,
        // и отменённая там высадка оставляла отпущенных в клетке
        if (event.getLevel().isClientSide() || !event.isDismounting()
                || !(event.getEntityBeingMounted() instanceof TripodEntity tripod)) {
            return;
        }
        var passenger = event.getEntityMounting();
        boolean alive = !tripod.isRemoved() && tripod.isAlive() && !passenger.isRemoved() && passenger.isAlive();
        boolean tipOut = tripod.probeState() != TentacleTip.State.STOWED
                || tripod.armState() != TentacleTip.State.STOWED;
        if (alive && tripod.isPilot(passenger) && tipOut && !tripod.isDowned()) {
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
