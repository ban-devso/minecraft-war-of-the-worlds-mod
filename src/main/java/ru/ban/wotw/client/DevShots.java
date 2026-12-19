package ru.ban.wotw.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.event.TickEvent;
import ru.ban.wotw.WotwMod;

/**
 * Кадры для проверки облика без человека у экрана (только с -Dwotw.devshots=true).
 * Скрипт кладёт в каталог игры файл devshot.txt с именем кадра (и словом gui,
 * если интерфейс нужен в кадре); клиент прячет интерфейс, снимает кадр в screenshots/<имя>.png и удаляет запрос.
 * «имя nogui N K» — серия из N кадров через каждые K кадров рендера: <имя>_00.png … (проверка движения).
 */
@EventBusSubscriber(modid = WotwMod.MODID, value = Dist.CLIENT)
public final class DevShots {
    private static final boolean ENABLED = Boolean.getBoolean("wotw.devshots");
    private static final String REQUEST = "devshot.txt";
    /** Кадров ожидания после скрытия интерфейса: в буфере должен быть кадр без него. */
    private static final int SETTLE_FRAMES = 3;

    private static final String INPUT_REQUEST = "devinput.txt";
    private static KeyMapping held;
    private static int heldTicks;
    private static String pending;
    private static int frames;
    private static boolean hadGui;
    private static int burstLeft;
    private static int burstEvery = 1;
    private static int burstIndex;

    private DevShots() {
    }

    @SubscribeEvent
    static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (!ENABLED || pending != null || mc.level == null) {
            return;
        }
        Path request = mc.gameDirectory.toPath().resolve(REQUEST);
        if (!Files.exists(request)) {
            return;
        }
        try {
            String[] words = Files.readString(request).strip().split("\\s+");
            Files.delete(request);
            pending = words[0].isEmpty() ? "devshot" : words[0];
            frames = 0;
            hadGui = mc.options.hideGui;
            // «имя gui» — кадр с интерфейсом (проверка HUD)
            mc.options.hideGui = !(words.length > 1 && words[1].equals("gui"));
            burstLeft = words.length > 2 ? Integer.parseInt(words[2]) : 0;
            burstEvery = words.length > 3 ? Math.max(1, Integer.parseInt(words[3])) : 1;
            burstIndex = 0;
        } catch (IOException | RuntimeException e) {
            WotwMod.LOGGER.warn("devshot request failed", e);
        }
    }

    /**
     * Нажатия для проверок: devinput.txt со строкой «клавиша тики» (forward, back,
     * attack, use, jump, sneak, cage, view) — клиент держит клавишу столько тиков;
     * «look yaw pitch» — повернуть взгляд игрока.
     */
    @SubscribeEvent
    static void onInputTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.START) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (!ENABLED || mc.level == null) {
            return;
        }
        Path request = mc.gameDirectory.toPath().resolve(INPUT_REQUEST);
        if (held == null && Files.exists(request)) {
            try {
                String[] words = Files.readString(request).strip().split("\\s+");
                Files.delete(request);
                if (words[0].equals("look") && mc.player != null && words.length >= 3) {
                    mc.player.setYRot(Float.parseFloat(words[1]));
                    mc.player.setXRot(Float.parseFloat(words[2]));
                    return;
                }
                held = key(mc, words[0]);
                heldTicks = words.length > 1 ? Integer.parseInt(words[1]) : 1;
                if (held != null) {
                    KeyMapping.click(held.getKey());
                }
            } catch (IOException | RuntimeException e) {
                WotwMod.LOGGER.warn("devinput request failed", e);
            }
        }
        if (held != null) {
            KeyMapping.set(held.getKey(), heldTicks-- > 0);
            if (heldTicks < 0) {
                held = null;
            }
        }
    }

    private static KeyMapping key(Minecraft mc, String name) {
        return switch (name) {
            case "forward" -> mc.options.keyUp;
            case "back" -> mc.options.keyDown;
            case "attack" -> mc.options.keyAttack;
            case "use" -> mc.options.keyUse;
            case "jump" -> mc.options.keyJump;
            case "sneak" -> mc.options.keyShift;
            case "cage" -> PilotClient.CAGE;
            case "view" -> PilotClient.VIEW;
            case "armcage" -> PilotClient.ARM_TO_CAGE;
            default -> null;
        };
    }

    @SubscribeEvent
    static void onRenderFrame(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (pending == null || ++frames < SETTLE_FRAMES) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (burstLeft > 0) {
            if ((frames - SETTLE_FRAMES) % burstEvery != 0) {
                return;
            }
            String name = String.format("%s_%02d.png", pending, burstIndex++);
            Screenshot.grab(mc.gameDirectory, name, mc.getMainRenderTarget(), message -> { });
            if (--burstLeft > 0) {
                return;
            }
            // Готовность серии — пустой кадр с исходным именем
            Screenshot.grab(mc.gameDirectory, pending + ".png", mc.getMainRenderTarget(), message -> { });
        } else {
            Screenshot.grab(mc.gameDirectory, pending + ".png", mc.getMainRenderTarget(),
                    message -> WotwMod.LOGGER.info("devshot {}: {}", pending, message.getString()));
        }
        WotwMod.LOGGER.info("devshot {} fps={}", pending, mc.getFps());
        mc.options.hideGui = hadGui;
        pending = null;
    }
}
