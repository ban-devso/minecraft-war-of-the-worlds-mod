package ru.ban.wotw.client;

import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import ru.ban.wotw.WotwMod;
import ru.ban.wotw.entity.TripodEntity;
import ru.ban.wotw.entity.tripod.TripodGeometry;

/**
 * Панель прочности триножника: видна, пока прицел наведён на машину (до 128
 * блоков), и несколько секунд после любого попадания по ней рядом с игроком.
 */
@EventBusSubscriber(modid = WotwMod.MODID, value = Dist.CLIENT)
public final class TripodHealthHud {

    private static final double AIM_RANGE = 128.0;
    private static final double HIT_RANGE = 96.0;
    private static final int SHOW_AFTER_HIT_TICKS = 100;
    private static final int FADE_TICKS = 20;
    private static final int BAR_WIDTH = 120;
    private static final int BAR_HEIGHT = 3;
    private static final int LEG_HEIGHT = 2;
    private static final int LEG_GAP = 3;
    private static final int LEG_SPACING = 6;
    private static final int TOP = 14;
    private static final int LABEL_HEIGHT = 8;
    private static final float LABEL_SCALE = 0.75f;
    private static final int OUTLINE = 0xC0000000;
    private static final int TRACK = 0x80303338;
    private static final int TICK = 0x60000000;
    private static final int HULL_TOP = 0xFFE0483A;
    private static final int HULL_BOTTOM = 0xFF8E1E16;
    private static final int LEG_OK = 0xFFB4BAC2;
    private static final int LEG_LOW = 0xFFE0A040;
    private static final int LEG_BROKEN = 0xFF6E1812;
    private static final int TEXT = 0xFFD8DCE0;
    private static final int HINT = 0xFFE0C070;
    private static final int THRESHOLD = 0xFFFFFFFF;
    public static final String KEY_DOWNED = "hud.wotw.tripod.downed";
    public static final String KEY_REPAIR = "hud.wotw.tripod.repair";
    public static final String KEY_OK = "hud.wotw.tripod.ok";
    public static final String KEY_NEEDED = "hud.wotw.tripod.needed";

    private static final Map<TripodEntity, float[]> LAST = new WeakHashMap<>();
    private static TripodEntity shown;
    private static int visibleTicks;

    private TripodHealthHud() {
    }

    public static void register(RegisterGuiOverlaysEvent event) {
        event.registerAbove(VanillaGuiOverlay.BOSS_EVENT_PROGRESS.id(), "tripod_health",
                (gui, graphics, partialTick, width, height) -> render(graphics, partialTick));
    }

    @SubscribeEvent
    static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            shown = null;
            return;
        }
        TripodEntity own = PilotClient.piloted();
        TripodEntity aimed = aimedTripod(mc);
        TripodEntity hit = recentlyHit(mc);
        // Свою машину пилот видит в HUD пилота
        aimed = aimed == own ? null : aimed;
        hit = hit == own ? null : hit;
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

    private static void render(GuiGraphics graphics, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (shown == null || mc.options.hideGui) {
            return;
        }
        float alpha = Mth.clamp(visibleTicks / (float) FADE_TICKS, 0.0f, 1.0f);
        Font font = mc.font;
        int centre = graphics.guiWidth() / 2;
        int left = centre - BAR_WIDTH / 2;
        float health = Mth.clamp(shown.getHealth() / shown.getMaxHealth(), 0.0f, 1.0f);

        // Подпись мелким шрифтом: имя и процент
        String label = shown.getDisplayName().getString().toUpperCase() + "  " + Math.round(health * 100) + "%";
        if (shown.isDowned()) {
            label += "  " + Component.translatable(KEY_DOWNED).getString();
        }
        graphics.pose().pushPose();
        graphics.pose().translate(centre, TOP, 0.0f);
        graphics.pose().scale(LABEL_SCALE, LABEL_SCALE, 1.0f);
        graphics.drawString(font, label, -font.width(label) / 2, 0, fade(TEXT, alpha), true);
        graphics.pose().popPose();

        int barTop = TOP + LABEL_HEIGHT;
        frame(graphics, left, barTop, BAR_WIDTH, BAR_HEIGHT, alpha);
        int filled = Math.round(BAR_WIDTH * health);
        graphics.fillGradient(left, barTop, left + filled, barTop + BAR_HEIGHT, fade(HULL_TOP, alpha),
                fade(HULL_BOTTOM, alpha));
        for (int q = 1; q < 4; q++) {
            int x = left + BAR_WIDTH * q / 4;
            graphics.fill(x, barTop, x + 1, barTop + BAR_HEIGHT, fade(TICK, alpha));
        }

        if (shown.isDowned()) {
            // Порог подъёма: до него корпус надо починить бронеплитами
            int x = left + Math.round(BAR_WIDTH * TripodEntity.RISE_HEALTH_FRACTION);
            graphics.fill(x, barTop - 1, x + 1, barTop + BAR_HEIGHT + 1, fade(THRESHOLD, alpha));
        }
        int legTop = barTop + BAR_HEIGHT + LEG_GAP;
        int legWidth = (BAR_WIDTH - LEG_SPACING * (TripodGeometry.LEGS - 1)) / TripodGeometry.LEGS;
        for (int i = 0; i < TripodGeometry.LEGS; i++) {
            float leg = Mth.clamp(shown.legHealthRatio(i), 0.0f, 1.0f);
            int x = left + i * (legWidth + LEG_SPACING);
            frame(graphics, x, legTop, legWidth, LEG_HEIGHT, alpha);
            int colour = leg <= 0.0f ? LEG_BROKEN : leg < 0.35f ? LEG_LOW : LEG_OK;
            if (leg <= 0.0f) {
                graphics.fill(x, legTop, x + legWidth, legTop + LEG_HEIGHT, fade(colour, alpha));
            } else {
                graphics.fill(x, legTop, x + Math.round(legWidth * leg), legTop + LEG_HEIGHT, fade(colour, alpha));
            }
        }
        if (shown.isDowned()) {
            int broken = 0;
            for (int i = 0; i < TripodGeometry.LEGS; i++) {
                broken += shown.legHealthRatio(i) <= 0.0f ? 1 : 0;
            }
            String hint = Component.translatable(KEY_REPAIR, broken,
                    Component.translatable(health >= TripodEntity.RISE_HEALTH_FRACTION ? KEY_OK : KEY_NEEDED),
                    Component.translatable(shown.isRayBroken() ? KEY_NEEDED : KEY_OK)).getString();
            graphics.pose().pushPose();
            graphics.pose().translate(centre, legTop + LEG_HEIGHT + 4, 0.0f);
            graphics.pose().scale(LABEL_SCALE, LABEL_SCALE, 1.0f);
            graphics.drawString(font, hint, -font.width(hint) / 2, 0, fade(HINT, alpha), true);
            graphics.pose().popPose();
        }
    }

    /** Тонкая тёмная рамка и подложка полосы. */
    private static void frame(GuiGraphics graphics, int x, int y, int width, int height, float alpha) {
        graphics.fill(x - 1, y - 1, x + width + 1, y + height + 1, fade(OUTLINE, alpha));
        graphics.fill(x, y, x + width, y + height, fade(TRACK, alpha));
    }

    private static int fade(int argb, float alpha) {
        int a = Math.round(((argb >>> 24) & 0xFF) * alpha);
        return (a << 24) | (argb & 0xFFFFFF);
    }
}
