package ru.ban.wotw.weapon;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import ru.ban.wotw.WotwMod;
import ru.ban.wotw.entity.TripodEntity;

/** Из клетки не выйти по Shift: только вырваться прыжками или если машина отпустит. */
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
        boolean free = tripod.isRemoved() || !tripod.isAlive() || passenger.isRemoved() || !passenger.isAlive()
                || tripod.grab().isReleasing(passenger) || tripod.isPilot(passenger);
        if (!free) {
            event.setCanceled(true);
        }
    }
}
