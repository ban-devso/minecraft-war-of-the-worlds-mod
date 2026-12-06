package ru.ban.wotw.datagen;

import java.util.function.Supplier;

import net.minecraft.data.PackOutput;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.common.data.LanguageProvider;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageType;
import ru.ban.wotw.WotwBlocks;
import ru.ban.wotw.WotwCreativeTabs;
import ru.ban.wotw.WotwDamageTypes;
import ru.ban.wotw.WotwEntities;
import ru.ban.wotw.WotwItems;
import ru.ban.wotw.WotwMod;
import ru.ban.wotw.WotwSounds;
import ru.ban.wotw.client.FieldGunHud;
import ru.ban.wotw.client.PilotClient;
import ru.ban.wotw.client.PilotHud;
import ru.ban.wotw.client.TripodHealthHud;
import ru.ban.wotw.entity.CylinderEntity;
import ru.ban.wotw.entity.TripodEntity;
import ru.ban.wotw.item.LinkTerminalItem;
import ru.ban.wotw.weapon.TentacleGrab;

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
        add(WotwBlocks.RED_WEED.get().getDescriptionId(), "Red Weed", "Красная трава");
        add(WotwBlocks.RED_WEED_MAT.get().getDescriptionId(), "Red Weed Mat", "Красная тина");
        add(WotwItems.FIELD_GUN.get().getDescriptionId(), "Field Gun", "Полевая пушка");
        add(WotwEntities.FIELD_GUN.get().getDescriptionId(), "Field Gun", "Полевая пушка");
        add(WotwItems.HE_SHELL.get().getDescriptionId(), "High-Explosive Shell", "Фугасный снаряд");
        add(WotwItems.SHRAPNEL_SHELL.get().getDescriptionId(), "Shrapnel Shell", "Шрапнель");
        add(WotwEntities.SHELL.get().getDescriptionId(), "Shell", "Снаряд");
        add(WotwEntities.CYLINDER.get().getDescriptionId(), "Martian Cylinder", "Марсианский цилиндр");
        add(WotwEntities.MARTIAN.get().getDescriptionId(), "Martian", "Марсианин");
        add(WotwItems.MARTIAN_SPAWN_EGG.get().getDescriptionId(), "Martian Spawn Egg", "Яйцо призыва марсианина");
        add(CylinderEntity.KEY_FOILED, "The Martians are dead — the invasion is foiled",
                "Марсиане мертвы — вторжение сорвано");
        add(WotwItems.JOINT_ASSEMBLY.get().getDescriptionId(), "Joint Assembly", "Суставной узел");
        add(WotwItems.MARTIAN_ALLOY_SCRAP.get().getDescriptionId(), "Martian Alloy Scrap", "Обломки марсианского сплава");
        add(WotwItems.MARTIAN_ALLOY_INGOT.get().getDescriptionId(), "Martian Alloy Ingot", "Слиток марсианского сплава");
        add(WotwItems.MARTIAN_SWORD.get().getDescriptionId(), "Martian Alloy Sword", "Меч из марсианского сплава");
        add(WotwItems.MARTIAN_PICKAXE.get().getDescriptionId(), "Martian Alloy Pickaxe", "Кирка из марсианского сплава");
        add(WotwItems.MARTIAN_AXE.get().getDescriptionId(), "Martian Alloy Axe", "Топор из марсианского сплава");
        add(WotwItems.MARTIAN_SHOVEL.get().getDescriptionId(), "Martian Alloy Shovel", "Лопата из марсианского сплава");
        add(WotwItems.MARTIAN_HOE.get().getDescriptionId(), "Martian Alloy Hoe", "Мотыга из марсианского сплава");
        add(WotwItems.MARTIAN_HELMET.get().getDescriptionId(), "Martian Alloy Helmet", "Шлем из марсианского сплава");
        add(WotwItems.MARTIAN_CHESTPLATE.get().getDescriptionId(), "Martian Alloy Chestplate",
                "Нагрудник из марсианского сплава");
        add(WotwItems.MARTIAN_LEGGINGS.get().getDescriptionId(), "Martian Alloy Leggings",
                "Поножи из марсианского сплава");
        add(WotwItems.MARTIAN_BOOTS.get().getDescriptionId(), "Martian Alloy Boots", "Ботинки из марсианского сплава");
        add(WotwItems.HAND_HEAT_RAY.get().getDescriptionId(), "Hand Heat-Ray", "Ручной тепловой луч");
        add(WotwItems.LINK_TERMINAL.get().getDescriptionId(), "Link Terminal", "Терминал связи");
        add(TentacleGrab.KEY_STRUGGLE, "Caged! Mash JUMP to break free: %s/%s",
                "Вы в клетке! Жмите ПРЫЖОК, чтобы вырваться: %s/%s");
        add(LinkTerminalItem.KEY_LINKED, "Link established", "Связь установлена");
        add(LinkTerminalItem.KEY_NONE, "No free machine within 112 blocks", "Нет свободной машины в 112 блоках");
        add(TripodEntity.KEY_SALVAGE, "Salvaging the wreck: %s/%s", "Разборка обломков: %s/%s");
        add(WotwItems.ARMOR_PLATE.get().getDescriptionId(), "Armour Plate", "Бронеплита");
        add(WotwItems.RAY_GENERATOR.get().getDescriptionId(), "Heat-Ray Generator", "Генератор теплового луча");
        add(TripodEntity.KEY_STATUS, "Broken legs: %s · hull %s%% (needs %s%%) · ray: %s",
                "Сломано ног: %s · корпус %s%% (нужно %s%%) · луч: %s");
        add(TripodEntity.KEY_RISING, "The machine is rising — it is yours now",
                "Машина поднимается — теперь она ваша");
        add(TripodEntity.KEY_NOT_NEEDED, "This part is not needed here", "Эта деталь здесь не нужна");
        add(TripodEntity.KEY_RAY_BROKEN, "broken", "сломан");
        add(TripodEntity.KEY_RAY_OK, "intact", "цел");
        add(TripodHealthHud.KEY_DOWNED, "DOWNED", "СБИТ");
        add(TripodHealthHud.KEY_REPAIR, "REPAIR: joints ×%s · hull %s · ray %s",
                "РЕМОНТ: узлы ×%s · корпус %s · луч %s");
        add(TripodHealthHud.KEY_OK, "✔", "✔");
        add(TripodHealthHud.KEY_NEEDED, "✘", "✘");
        add(PilotClient.CATEGORY, "War of the Worlds", "Война миров");
        add(PilotClient.CAGE.getName(), "Tripod: open cage", "Триножник: открыть клетку");
        add(PilotClient.VIEW.getName(), "Tripod: hood view / third person", "Триножник: вид из колпака / третье лицо");
        add(PilotClient.ARM_TO_CAGE.getName(), "Tripod: grapple to cage", "Триножник: щупальце-рука в клетку");
        add(PilotHud.KEY_LINK, "LINK ESTABLISHED", "СВЯЗЬ УСТАНОВЛЕНА");
        add(PilotHud.KEY_ANGLE, "OUT OF SECTOR", "ВНЕ СЕКТОРА");
        add(PilotHud.KEY_HULL, "HULL", "КОРПУС");
        add(PilotHud.KEY_LEGS, "LEGS", "НОГИ");
        add(PilotHud.KEY_RAY, "HEAT-RAY", "ЛУЧ");
        add(PilotHud.KEY_SMOKE, "BLACK SMOKE", "ЧЁРНЫЙ ДЫМ");
        add(PilotHud.KEY_TENTACLE, "TENTACLE", "ЩУПАЛЬЦЕ");
        add(PilotHud.KEY_READY, "READY", "ГОТОВ");
        add(PilotHud.KEY_CHARGING, "CHARGING", "ЗАРЯДКА");
        add(PilotHud.KEY_FIRING, "FIRING", "ОГОНЬ");
        add(PilotHud.KEY_BROKEN, "BROKEN", "СЛОМАН");
        add(PilotHud.KEY_COOLING, "COOLING", "ПЕРЕЗАРЯДКА");
        add(PilotHud.KEY_REACHING, "REACHING", "ТЯНЕТСЯ");
        add(PilotHud.KEY_CAMERA, "CAMERA", "КАМЕРА");
        add(PilotHud.KEY_DEPLOYING, "LOWERING", "ОПУСКАЕТСЯ");
        add(PilotHud.KEY_LINKED, "ON LINK", "НА СВЯЗИ");
        add(PilotHud.KEY_STOWING, "STOWING", "СВОРАЧИВАЕТСЯ");
        add(PilotHud.KEY_PROBE_TITLE, "PROBE CAMERA", "КАМЕРА-ЩУПАЛЬЦЕ");
        add(PilotHud.KEY_PROBE_RANGE, "RANGE %s / %s", "ДО МАШИНЫ %s / %s");
        add(PilotHud.KEY_PROBE_HEIGHT, "HEIGHT %s", "ВЫСОТА %s");
        add(PilotHud.KEY_PROBE_LAMP_ON, "LAMP ON", "ФОНАРЬ ВКЛ");
        add(PilotHud.KEY_PROBE_LAMP_OFF, "LAMP OFF", "ФОНАРЬ ВЫКЛ");
        add(PilotHud.KEY_PROBE_SWITCH, "SWITCHING TO CAMERA", "ПЕРЕДАЧА С КАМЕРЫ");
        add(PilotHud.KEY_PROBE_CONTROLS,
                "WASD CRAWL   MOUSE LOOK   SPACE/SHIFT UP/DOWN   LMB LAMP   RMB/WHEEL STOW",
                "WASD ПОЛЗТИ   МЫШЬ СМОТРЕТЬ   ПРОБЕЛ/SHIFT ВЫШЕ/НИЖЕ   ЛКМ ФОНАРЬ   ПКМ/КОЛЕСО СВЕРНУТЬ");
        add(PilotHud.KEY_ARM, "GRAPPLE", "ЩУПАЛЬЦЕ-РУКА");
        add(PilotHud.KEY_CARRYING, "HOLDING", "ДЕРЖИТ");
        add(PilotHud.KEY_ARM_TITLE, "GRAPPLE TENTACLE", "ЩУПАЛЬЦЕ-РУКА");
        add(PilotHud.KEY_ARM_HOLDING, "HOLDING: %s", "ДЕРЖИТ: %s");
        add(PilotHud.KEY_ARM_EMPTY, "CLAW EMPTY", "КЛЕШНЯ ПУСТА");
        add(PilotHud.KEY_ARM_BREAKING, "BREAKING", "ВЫЛАМЫВАЕТ");
        add(PilotHud.KEY_ARM_CONTROLS,
                "WASD CRAWL   SPACE/SHIFT UP/DOWN   LMB GRAB/THROW, HOLD BREAK   R TO CAGE   RMB/WHEEL STOW",
                "WASD ПОЛЗТИ   ПРОБЕЛ/SHIFT ВЫШЕ/НИЖЕ   ЛКМ ХВАТАТЬ/БРОСИТЬ, ДЕРЖАТЬ ЛОМАТЬ   R В КЛЕТКУ   "
                        + "ПКМ/КОЛЕСО СВЕРНУТЬ");
        add(PilotHud.KEY_CAGE, "CAGE %s/%s", "КЛЕТКА %s/%s");
        add(PilotHud.KEY_LIFE, "LIFE SENSED: %s", "ПРИЗНАКИ ЖИЗНИ: %s");
        add(PilotHud.KEY_CONTROLS, "W WALK   LMB FIRE   RMB/WHEEL WEAPON   G CAGE   V VIEW   SHIFT LEAVE",
                "W ХОД   ЛКМ ОГОНЬ   ПКМ/КОЛЕСО ОРУЖИЕ   G КЛЕТКА   V ВИД   SHIFT ВЫХОД");
        add(FieldGunHud.KEY_HE, "HE SHELL", "ФУГАС");
        add(FieldGunHud.KEY_SHRAPNEL, "SHRAPNEL", "ШРАПНЕЛЬ");
        add(FieldGunHud.KEY_EMPTY, "NO SHELLS", "НЕТ СНАРЯДОВ");
        add(FieldGunHud.KEY_RELOADING, "LOADING", "ЗАРЯЖАЮ");
        add(FieldGunHud.KEY_READY, "READY", "ГОТОВО");
        add(FieldGunHud.KEY_HINT, "SPACE  FIRE    SHIFT  LEAVE", "ПРОБЕЛ  ОГОНЬ    SHIFT  СОЙТИ");
        add(WotwItems.SMOKE_CANISTER.get().getDescriptionId(), "Black Smoke Canister", "Канистра чёрного дыма");
        add(WotwEntities.SMOKE_CANISTER.get().getDescriptionId(), "Black Smoke Canister", "Канистра чёрного дыма");
        addDeath(WotwDamageTypes.HEAT_RAY, "%1$s was burned by the Heat-Ray of %2$s",
                "%1$s сожжён тепловым лучом: %2$s");
        addDeath(WotwDamageTypes.BLACK_SMOKE, "%1$s choked on the Black Smoke of %2$s",
                "%1$s задохнулся в чёрном дыме: %2$s");

        addSubtitle(WotwSounds.TRIPOD_ULLA, "Tripod hoots: Ulla!", "Триножник воет: «Улла!»");
        addSubtitle(WotwSounds.TRIPOD_DEATH, "Tripod wails and dies", "Триножник воет и замирает");
        addSubtitle(WotwSounds.TRIPOD_STEP, "Tripod steps", "Шаг триножника");
        addSubtitle(WotwSounds.TRIPOD_STEAM, "Steam hisses", "Шипит пар");
        addSubtitle(WotwSounds.TRIPOD_HURT, "Tripod armour rings", "Звенит броня триножника");
        addSubtitle(WotwSounds.TRIPOD_AMBIENT, "Tripod creaks", "Скрипит триножник");
        addSubtitle(WotwSounds.HEAT_RAY_CHARGE, "Heat-Ray charges", "Заряжается тепловой луч");
        addSubtitle(WotwSounds.FIELD_GUN_FIRE, "Field gun fires", "Выстрел пушки");
        addSubtitle(WotwSounds.FIELD_GUN_LOAD, "Field gun loaded", "Пушка заряжена");
        addSubtitle(WotwSounds.HEAT_RAY_LOOP, "Heat-Ray hums", "Гудит тепловой луч");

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
        addConfig("cameraRange", "Camera reach from the machine", "Дальность камеры от машины");
        addConfig("cameraLampLight", "Camera lamp lights the world", "Фонарь камеры освещает мир");
        addConfig("invasion", "Invasion", "Вторжение");
        addConfig("invasionEnabled", "Natural invasions", "Вторжения без команды");
        addConfig("firstInvasionDay", "First invasion day", "День первого вторжения");
        addConfig("nightlyChance", "Chance per night", "Шанс за ночь");
        addConfig("landingMinDistance", "Min landing distance", "Наименьшая дистанция падения");
        addConfig("landingMaxDistance", "Max landing distance", "Наибольшая дистанция падения");
        addConfig("cylinderCoolTicks", "Cylinder cooling, ticks", "Остывание цилиндра, тиков");
        addConfig("cylinderUnscrewTicks", "Lid unscrewing, ticks", "Отвинчивание крышки, тиков");
        addConfig("assemblyTicks", "Machine assembly, ticks", "Сборка машины, тиков");
        addConfig("craterRadius", "Crater radius", "Радиус кратера");
        addConfig("craterBlocksPerTick", "Crater blocks per tick", "Блоков кратера за тик");
        addConfig("redWeedRadius", "Red weed radius", "Радиус красной травы");
        addConfig("microbeDays", "Days until microbes", "Дней до гибели от микробов");
        addConfig("player", "Player", "Игрок");
        addConfig("fieldGunReloadTicks", "Field gun reload, ticks", "Перезарядка пушки, тиков");
        addConfig("handHeatRayRange", "Hand Heat-Ray range", "Дальность ручного луча");
        addConfig("visibleBeam", "Bright Heat-Ray beam", "Яркий тепловой луч");
        addConfig("steamParticles", "Joint steam", "Пар из суставов");
        addConfig("cameraShake", "Camera shake from steps", "Тряска камеры от шагов");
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

    private void addSubtitle(Supplier<SoundEvent> event, String english, String russianText) {
        add(WotwSoundProvider.subtitle(event), english, russianText);
    }

    private void addConfig(String key, String english, String russianText) {
        add(CONFIG + key, english, russianText);
    }
}
