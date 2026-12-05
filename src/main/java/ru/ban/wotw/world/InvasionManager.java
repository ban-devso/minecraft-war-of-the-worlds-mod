package ru.ban.wotw.world;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import ru.ban.wotw.WotwMod;
import ru.ban.wotw.config.WotwConfig;
import ru.ban.wotw.entity.CylinderEntity;

/**
 * Вторжение: в начале каждой ночи (начиная с firstInvasionDay) с шансом nightlyChance
 * у случайного игрока, в 64–200 блоках от него, падает цилиндр. Помнит последнюю
 * проверенную ночь, чтобы не бросить два цилиндра за одну.
 */
@EventBusSubscriber(modid = WotwMod.MODID)
public final class InvasionManager extends SavedData {
    private static final String NAME = WotwMod.MODID + "_invasion";
    private static final long DAY = 24000L;
    private static final long NIGHT_START = 13000L;

    private long lastNight = -1;
    private int launched;
    /** Игровое время последней высадки: через microbeDays после неё гибнет красная трава. */
    private long lastLanding = Long.MIN_VALUE;

    private static InvasionManager get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(InvasionManager::new, InvasionManager::load, null), NAME);
    }

    private static InvasionManager load(CompoundTag tag, HolderLookup.Provider registries) {
        InvasionManager manager = new InvasionManager();
        manager.lastNight = tag.getLong("LastNight");
        manager.launched = tag.getInt("Launched");
        manager.lastLanding = tag.contains("LastLanding") ? tag.getLong("LastLanding") : Long.MIN_VALUE;
        return manager;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putLong("LastNight", lastNight);
        tag.putInt("Launched", launched);
        tag.putLong("LastLanding", lastLanding);
        return tag;
    }

    /** Микробы уже взялись за марсианскую жизнь: после последней высадки прошло microbeDays дней. */
    public static boolean microbesActive(ServerLevel level) {
        ServerLevel overworld = level.getServer().overworld();
        long landing = get(overworld).lastLanding;
        return landing != Long.MIN_VALUE && overworld.getGameTime() - landing >= WotwConfig.MICROBE_DAYS.get() * DAY;
    }

    /** Отладка: сдвинуть последнюю высадку в прошлое, чтобы микробы взялись сразу. */
    public static void ageLanding(ServerLevel level, long ticks) {
        InvasionManager manager = get(level.getServer().overworld());
        manager.lastLanding = (manager.lastLanding == Long.MIN_VALUE ? level.getGameTime() : manager.lastLanding)
                - ticks;
        manager.setDirty();
    }

    @SubscribeEvent
    static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD
                || !WotwConfig.INVASION_ENABLED.get()) {
            return;
        }
        long time = level.getDayTime();
        long day = time / DAY;
        if (time % DAY < NIGHT_START || day < WotwConfig.FIRST_INVASION_DAY.get()) {
            return;
        }
        InvasionManager manager = get(level);
        if (manager.lastNight == day) {
            return;
        }
        manager.lastNight = day;
        manager.setDirty();
        if (level.random.nextDouble() < WotwConfig.NIGHTLY_CHANCE.get()) {
            launchNearRandomPlayer(level);
        }
    }

    /** Падение цилиндра возле случайного игрока; null — игроков нет. */
    public static CylinderEntity launchNearRandomPlayer(ServerLevel level) {
        List<ServerPlayer> players = level.players();
        if (players.isEmpty()) {
            return null;
        }
        ServerPlayer player = players.get(level.random.nextInt(players.size()));
        return launchNear(level, player.blockPosition(), level.random);
    }

    public static CylinderEntity launchNear(ServerLevel level, BlockPos origin, RandomSource random) {
        int min = WotwConfig.LANDING_MIN_DISTANCE.get();
        int max = Math.max(min, WotwConfig.LANDING_MAX_DISTANCE.get());
        double angle = random.nextDouble() * Mth.TWO_PI;
        double distance = min + random.nextDouble() * (max - min);
        BlockPos at = origin.offset((int) (Math.cos(angle) * distance), 0, (int) (Math.sin(angle) * distance));
        return launch(level, at);
    }

    public static CylinderEntity launch(ServerLevel level, BlockPos at) {
        CylinderEntity cylinder = CylinderEntity.launch(level, at);
        if (cylinder != null) {
            InvasionManager manager = get(level);
            manager.launched++;
            manager.lastLanding = level.getGameTime();
            manager.setDirty();
            WotwMod.LOGGER.info("cylinder launched to {}", at);
        }
        return cylinder;
    }
}
