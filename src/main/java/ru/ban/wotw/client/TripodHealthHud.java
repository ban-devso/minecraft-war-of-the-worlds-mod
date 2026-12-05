package ru.ban.wotw.client;

import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import ru.ban.wotw.WotwMod;
import ru.ban.wotw.entity.TripodEntity;
import ru.ban.wotw.entity.tripod.TripodGeometry;

/**
 * Панель прочности триножника: видна, пока прицел наведён на машину (до 128
 * блоков), и несколько секунд после любого попадания по ней рядом с игроком.
 */
@EventBusSubscriber(modid = WotwMod.MODID, value = Dist.CLIENT)
public final class TripodHealthHud {
    public static final String KEY_HULL = "hud.wotw.tripod.hull";
    public static final String KEY_LEG = "hud.wotw.tripod.leg";

    private static final double AIM_RANGE = 128.0;
    private static final double HIT_RANGE = 96.0;
    private static final int SHOW_AFTER_HIT_TICKS = 100;
    private static final int FADE_TICKS = 20;
    private static final int BAR_WIDTH = 182;
    private static final int LEG_BAR_WIDTH = 56;
    private static final int TOP = 22;
    private static final int PANEL = 0xA0101214;
    private static final int TRACK = 0xFF2A2C30;
    private static final int HULL = 0xFFB02A20;
    private static final int LEG_OK = 0xFF9AA0A8;
    private static final int LEG_LOW = 0xFFC8862A;
    private static final int LEG_BROKEN = 0xFF7A1A14;
    private static final int TEXT = 0xFFE6E8EB;
    private static final int TEXT_DIM = 0xFFA0A4AA;

    private static final Map<TripodEntity, float[]> LAST = new WeakHashMap<>();
    private static TripodEntity shown;
    private static int visibleTicks;

    private TripodHealthHud() {
    }

    public static void register(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.BOSS_OVERLAY, WotwMod.id("tripod_health"), TripodHealthHud::render);
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            shown = null;
            return;
        }
        TripodEntity aimed = aimedTripod(mc);
        TripodEntity hit = recentlyHit(mc);
        if (aimed != null) {
            shown = aimed;
            visibleTicks = Math.max(visibleTicks, FADE_TICKS);
        }
        if (hit != null) {
            shown = hit;
            visibleTicks = SHOW_AFTER_HIT_TICKS;
        }
        if (aimed == null && hit == null && visibleTicks > 0) {
            visibleTicks--;
        }
        if (shown != null && (shown.isRemoved() || visibleTicks <= 0)) {
            shown = null;
        }
    }

    /** Луч из камеры по хитбоксам частей машины (колпак, корпус, ноги). */
    private static TripodEntity aimedTripod(Minecraft mc) {
        Entity camera = mc.getCameraEntity();
        if (camera == null) {
            return null;
        }
        Vec3 from = camera.getEyePosition();
        Vec3 to = from.add(camera.getViewVector(1.0f).scale(AIM_RANGE));
        AABB area = new AABB(from, to).inflate(TripodGeometry.REST_FOOT_RADIUS);
        TripodEntity best = null;
        double bestDistance = Double.MAX_VALUE;
        for (TripodEntity tripod : mc.level.getEntitiesOfClass(TripodEntity.class, area)) {
            for (var part : tripod.getParts()) {
                Optional<Vec3> point = part.getBoundingBox().clip(from, to);
                if (point.isPresent() && point.get().distanceToSqr(from) < bestDistance) {
                    best = tripod;
                    bestDistance = point.get().distanceToSqr(from);
                }
            }
        }
        return best;
    }

    /** Машина рядом, у которой с прошлого тика убыла прочность корпуса или ноги. */
    private static TripodEntity recentlyHit(Minecraft mc) {
        TripodEntity hit = null;
        AABB area = mc.player.getBoundingBox().inflate(HIT_RANGE);
        for (TripodEntity tripod : mc.level.getEntitiesOfClass(TripodEntity.class, area)) {
            float[] now = snapshot(tripod);
            float[] before = LAST.put(tripod, now);
            if (before == null) {
                continue;
            }
            for (int i = 0; i < now.length; i++) {
                if (now[i] < before[i] - 1.0e-4f) {
                    hit = tripod;
                    break;
                }
            }
        }
        return hit;
    }

    private static float[] snapshot(TripodEntity tripod) {
        float[] values = new float[TripodGeometry.LEGS + 1];
        values[0] = tripod.getHealth() / tripod.getMaxHealth();
        for (int i = 0; i < TripodGeometry.LEGS; i++) {
            values[i + 1] = tripod.legHealthRatio(i);
        }
        return values;
    }

    private static void render(GuiGraphics graphics, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (shown == null || mc.options.hideGui) {
            return;
        }
        float alpha = Mth.clamp(visibleTicks / (float) FADE_TICKS, 0.0f, 1.0f);
        Font font = mc.font;
        int centre = graphics.guiWidth() / 2;
        int left = centre - BAR_WIDTH / 2;
        int top = TOP;

        graphics.fill(left - 6, top - 4, left + BAR_WIDTH + 6, top + 42, fade(PANEL, alpha));
        Component name = shown.getDisplayName();
        float health = Mth.clamp(shown.getHealth() / shown.getMaxHealth(), 0.0f, 1.0f);
        graphics.drawString(font, name, centre - font.width(name) / 2, top, fade(TEXT, alpha), true);
        int barTop = top + 11;
        bar(graphics, left, barTop, BAR_WIDTH, 5, health, fade(HULL, alpha), alpha);
        String percent = Math.round(health * 100) + "%";
        Component hull = Component.translatable(KEY_HULL);
        graphics.drawString(font, hull, left, barTop + 7, fade(TEXT_DIM, alpha), false);
        graphics.drawString(font, percent, left + BAR_WIDTH - font.width(percent), barTop + 7,
                fade(TEXT_DIM, alpha), false);

        int legTop = barTop + 19;
        int gap = (BAR_WIDTH - LEG_BAR_WIDTH * TripodGeometry.LEGS) / (TripodGeometry.LEGS - 1);
        for (int i = 0; i < TripodGeometry.LEGS; i++) {
            float leg = Mth.clamp(shown.legHealthRatio(i), 0.0f, 1.0f);
            int x = left + i * (LEG_BAR_WIDTH + gap);
            int colour = leg <= 0.0f ? LEG_BROKEN : leg < 0.35f ? LEG_LOW : LEG_OK;
            bar(graphics, x, legTop, LEG_BAR_WIDTH, 3, leg, fade(colour, alpha), alpha);
            Component label = Component.translatable(KEY_LEG, i + 1);
            graphics.drawString(font, label, x, legTop + 5, fade(TEXT_DIM, alpha), false);
        }
    }

    private static void bar(GuiGraphics graphics, int x, int y, int width, int height, float value, int colour,
                            float alpha) {
        graphics.fill(x, y, x + width, y + height, fade(TRACK, alpha));
        graphics.fill(x, y, x + Math.round(width * value), y + height, colour);
    }

    private static int fade(int argb, float alpha) {
        int a = Math.round(((argb >>> 24) & 0xFF) * alpha);
        return (a << 24) | (argb & 0xFFFFFF);
    }
}
