package ru.ban.wotw.weapon;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import ru.ban.wotw.WotwMod;
import ru.ban.wotw.config.WotwConfig;

/**
 * Облака чёрного дыма по измерениям. Облака живут в памяти сервера и при
 * перезапуске не сохраняются: дым рассеивается за минуты.
 */
@EventBusSubscriber(modid = WotwMod.MODID)
public final class BlackSmokeManager {
    private static final Map<ServerLevel, List<BlackSmokeCloud>> CLOUDS = new IdentityHashMap<>();

    private BlackSmokeManager() {
    }

    public static void release(ServerLevel level, Vec3 at, Entity owner) {
        CLOUDS.computeIfAbsent(level, l -> new ArrayList<>()).add(new BlackSmokeCloud(level, BlockPos.containing(at), owner));
    }

    public static List<BlackSmokeCloud> clouds(ServerLevel level) {
        return CLOUDS.getOrDefault(level, List.of());
    }

    @SubscribeEvent
    static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (!(event.level instanceof ServerLevel level)) {
            return;
        }
        List<BlackSmokeCloud> clouds = CLOUDS.get(level);
        if (clouds == null || level.getGameTime() % WotwConfig.SMOKE_UPDATE_INTERVAL.get() != 0) {
            return;
        }
        for (BlackSmokeCloud cloud : clouds) {
            cloud.update(level);
        }
        clouds.removeIf(BlackSmokeCloud::isGone);
    }

    @SubscribeEvent
    static void onLevelUnload(LevelEvent.Unload event) {
        CLOUDS.remove(event.getLevel());
    }
}
