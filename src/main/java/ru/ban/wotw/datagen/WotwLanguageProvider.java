package ru.ban.wotw.datagen;

import net.minecraft.data.PackOutput;
import net.neoforged.neoforge.common.data.LanguageProvider;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageType;
import ru.ban.wotw.WotwBlocks;
import ru.ban.wotw.WotwCreativeTabs;
import ru.ban.wotw.WotwDamageTypes;
import ru.ban.wotw.WotwEntities;
import ru.ban.wotw.WotwItems;
import ru.ban.wotw.WotwMod;

/** Обе локали в одной таблице, чтобы ключи не расходились. */
final class WotwLanguageProvider extends LanguageProvider {
    static final String EN_US = "en_us";
    static final String RU_RU = "ru_ru";

    private static final String CONFIG = WotwMod.MODID + ".configuration.";

    private final boolean russian;

    WotwLanguageProvider(PackOutput output, String locale) {
        super(output, WotwMod.MODID, locale);
        this.russian = RU_RU.equals(locale);
    }

    @Override
    protected void addTranslations() {
        add(WotwCreativeTabs.TITLE_KEY, "War of the Worlds", "Война миров");
        add(WotwEntities.TRIPOD.get().getDescriptionId(), "Martian Tripod", "Марсианский триножник");
        add(WotwItems.TRIPOD_SPAWN_EGG.get().getDescriptionId(),
                "Martian Tripod Spawn Egg", "Яйцо призыва триножника");

        add(WotwBlocks.BLACK_POWDER.get().getDescriptionId(), "Black Powder", "Чёрный порошок");
        add(WotwItems.SMOKE_CANISTER.get().getDescriptionId(), "Black Smoke Canister", "Канистра чёрного дыма");
        add(WotwEntities.SMOKE_CANISTER.get().getDescriptionId(), "Black Smoke Canister", "Канистра чёрного дыма");
        addDeath(WotwDamageTypes.HEAT_RAY, "%1$s was burned by the Heat-Ray of %2$s",
                "%1$s сожжён тепловым лучом: %2$s");
        addDeath(WotwDamageTypes.BLACK_SMOKE, "%1$s choked on the Black Smoke of %2$s",
                "%1$s задохнулся в чёрном дыме: %2$s");

        addConfig("title", "War of the Worlds", "Война миров");
        addConfig("world", "World", "Мир");
        addConfig("blockEditsPerTick", "Block edits per tick", "Изменений блоков за тик");
        addConfig("respectMobGriefing", "Respect mobGriefing", "Учитывать mobGriefing");
        addConfig("tripod", "Tripod", "Триножник");
        addConfig("strideSpeed", "Stride speed", "Скорость шага");
        addConfig("maxStepHeight", "Max step height", "Наибольший перешагиваемый перепад");
        addConfig("ullaCallRadius", "Ulla call radius", "Радиус сигнала «улла»");
        addConfig("heatRay", "Heat-Ray", "Тепловой луч");
        addConfig("heatRayRange", "Range", "Дальность");
        addConfig("heatRayChargeTicks", "Charge time, ticks", "Зарядка, тиков");
        addConfig("heatRayDamage", "Damage per tick", "Урон за тик");
        addConfig("heatRayMeltsStone", "Melt stone into magma", "Плавить камень в магму");
        addConfig("blackSmoke", "Black Smoke", "Чёрный дым");
        addConfig("smokeMaxCells", "Max cells per cloud", "Клеток в облаке");
        addConfig("smokeUpdateInterval", "Update interval, ticks", "Период пересчёта, тиков");
        addConfig("smokeDamage", "Damage per update", "Урон за пересчёт");
        addConfig("tentacle", "Tentacles and cage", "Щупальца и клетка");
        addConfig("tentacleRange", "Grab range", "Дальность захвата");
        addConfig("cageCapacity", "Cage capacity", "Вместимость клетки");
        addConfig("tentacleLiftTicks", "Lift time, ticks", "Подъём в клетку, тиков");
        addConfig("invasion", "Invasion", "Вторжение");
        addConfig("invasionEnabled", "Natural invasions", "Вторжения без команды");
        addConfig("firstInvasionDay", "First invasion day", "День первого вторжения");
        addConfig("nightlyChance", "Chance per night", "Шанс за ночь");
        addConfig("landingMinDistance", "Min landing distance", "Наименьшая дистанция падения");
        addConfig("landingMaxDistance", "Max landing distance", "Наибольшая дистанция падения");
        addConfig("redWeedRadius", "Red weed radius", "Радиус красной травы");
        addConfig("microbeDays", "Days until microbes", "Дней до гибели от микробов");
        addConfig("player", "Player", "Игрок");
        addConfig("fieldGunReloadTicks", "Field gun reload, ticks", "Перезарядка пушки, тиков");
        addConfig("handHeatRayRange", "Hand Heat-Ray range", "Дальность ручного луча");
        addConfig("visibleBeam", "Visible Heat-Ray beam", "Видимый тепловой луч");
        addConfig("steamParticles", "Joint steam", "Пар из суставов");
        addConfig("pilotHud", "Pilot HUD", "HUD пилота");
        addConfig("thirdPersonDistance", "Third-person distance", "Дистанция камеры от третьего лица");
    }

    private void add(String key, String english, String russianText) {
        add(key, russian ? russianText : english);
    }

    private void addDeath(ResourceKey<DamageType> type, String english, String russianText) {
        String key = "death.attack." + WotwDamageTypes.msgId(type);
        add(key, english, russianText);
        add(key + ".player", english, russianText);
    }

    private void addConfig(String key, String english, String russianText) {
        add(CONFIG + key, english, russianText);
    }
}
