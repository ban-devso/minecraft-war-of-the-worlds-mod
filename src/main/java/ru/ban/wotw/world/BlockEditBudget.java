package ru.ban.wotw.world;

import java.util.IdentityHashMap;
import java.util.Map;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.TickEvent;
import ru.ban.wotw.WotwMod;
import ru.ban.wotw.config.WotwConfig;

/**
 * Общий на измерение бюджет изменений блоков за тик для всех машин мода.
 * Всё, что меняет мир, спрашивает разрешение здесь: так учитываются и
 * {@code mobGriefing}, и предел нагрузки на сервер.
 */
@EventBusSubscriber(modid = WotwMod.MODID)
public final class BlockEditBudget {
    private static final Map<ServerLevel, Integer> USED = new IdentityHashMap<>();

    private BlockEditBudget() {
    }

    @SubscribeEvent
    static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.START) {
            return;
        }
        USED.clear();
    }

    /** Разрешено ли этой сущности менять мир вообще (без расхода бюджета). */
    public static boolean mayGrief(ServerLevel level, Entity source) {
        return !WotwConfig.RESPECT_MOB_GRIEFING.get() || ForgeEventFactory.getMobGriefingEvent(level, source);
    }

    /** Списывает одно изменение блока; {@code false} — в этом тике больше нельзя. */
    public static boolean tryConsume(ServerLevel level, Entity source) {
        if (!mayGrief(level, source)) {
            return false;
        }
        int used = USED.getOrDefault(level, 0);
        if (used >= WotwConfig.BLOCK_EDITS_PER_TICK.get()) {
            return false;
        }
        USED.put(level, used + 1);
        return true;
    }
}
