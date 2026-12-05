package ru.ban.wotw.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import ru.ban.wotw.WotwMod;

/**
 * Кадры для проверки облика без человека у экрана (только с -Dwotw.devshots=true).
 * Скрипт кладёт в каталог игры файл devshot.txt с именем кадра (и словом gui,
 * если интерфейс нужен в кадре); клиент прячет интерфейс, снимает кадр в screenshots/<имя>.png и удаляет запрос.
 */
@EventBusSubscriber(modid = WotwMod.MODID, value = Dist.CLIENT)
public final class DevShots {
    private static final boolean ENABLED = Boolean.getBoolean("wotw.devshots");
    private static final String REQUEST = "devshot.txt";
    /** Кадров ожидания после скрытия интерфейса: в буфере должен быть кадр без него. */
    private static final int SETTLE_FRAMES = 3;

    private static String pending;
    private static int frames;
    private static boolean hadGui;

    private DevShots() {
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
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
        } catch (IOException e) {
            WotwMod.LOGGER.warn("devshot request failed", e);
        }
    }

    @SubscribeEvent
    static void onRenderFrame(RenderFrameEvent.Post event) {
        if (pending == null || ++frames < SETTLE_FRAMES) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Screenshot.grab(mc.gameDirectory, pending + ".png", mc.getMainRenderTarget(),
                message -> WotwMod.LOGGER.info("devshot {}: {}", pending, message.getString()));
        mc.options.hideGui = hadGui;
        pending = null;
    }
}
