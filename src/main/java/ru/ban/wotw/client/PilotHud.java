package ru.ban.wotw.client;

import java.util.Random;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import ru.ban.wotw.WotwMod;
import ru.ban.wotw.config.WotwClientConfig;
import ru.ban.wotw.config.WotwConfig;
import ru.ban.wotw.entity.TripodEntity;
import ru.ban.wotw.entity.TripodPilot;
import ru.ban.wotw.entity.tripod.TripodGeometry;
import ru.ban.wotw.weapon.HeatRay;
import ru.ban.wotw.weapon.TentacleGrab;

/**
 * HUD «нейросвязи» пилота (по мотивам референса): веки открываются при
 * подключении, лента курса, кольцевой прицел и «вне сектора», прочность колпака
 * и ног, оружие со статусом, клетка, признаки жизни и радар, строка клавиш.
 */
public final class PilotHud {
    private static final String P = "hud.wotw.pilot.";
    public static final String KEY_LINK = P + "link";
    public static final String KEY_ANGLE = P + "angle";
    public static final String KEY_HULL = P + "hull";
    public static final String KEY_LEGS = P + "legs";
    public static final String KEY_RAY = P + "ray";
    public static final String KEY_SMOKE = P + "smoke";
    public static final String KEY_TENTACLE = P + "tentacle";
    public static final String KEY_READY = P + "ready";
    public static final String KEY_CHARGING = P + "charging";
    public static final String KEY_FIRING = P + "firing";
    public static final String KEY_BROKEN = P + "broken";
    public static final String KEY_COOLING = P + "cooling";
    public static final String KEY_REACHING = P + "reaching";
    public static final String KEY_CAGE = P + "cage";
    public static final String KEY_LIFE = P + "life";
    public static final String KEY_CONTROLS = P + "controls";
    public static final String KEY_CAMERA = P + "camera";
    public static final String KEY_DEPLOYING = P + "deploying";
    public static final String KEY_LINKED = P + "linked";
    public static final String KEY_STOWING = P + "stowing";
    public static final String KEY_PROBE_TITLE = P + "probe.title";
    public static final String KEY_PROBE_RANGE = P + "probe.range";
    public static final String KEY_PROBE_HEIGHT = P + "probe.height";
    public static final String KEY_PROBE_LAMP_ON = P + "probe.lamp_on";
    public static final String KEY_PROBE_LAMP_OFF = P + "probe.lamp_off";
    public static final String KEY_PROBE_SWITCH = P + "probe.switch";
    public static final String KEY_PROBE_CONTROLS = P + "probe.controls";
    public static final String KEY_ARM = P + "arm";
    public static final String KEY_CARRYING = P + "carrying";
    public static final String KEY_ARM_TITLE = P + "arm.title";
    public static final String KEY_ARM_HOLDING = P + "arm.holding";
    public static final String KEY_ARM_EMPTY = P + "arm.empty";
    public static final String KEY_ARM_BREAKING = P + "arm.breaking";
    public static final String KEY_ARM_CONTROLS = P + "arm.controls";

    private static final int LID_TICKS = 24;
    private static final int LINK_SHOW_FROM = 20;
    private static final int LINK_SHOW_TO = 110;
    private static final float SMALL = 0.75f;
    private static final int GREEN = 0xFFA8E6B0;
    private static final int DIM = 0xFF6E9C78;
    private static final int FAINT = 0x806E9C78;
    private static final int RED = 0xFFE05A48;
    private static final int AMBER = 0xFFE0B050;
    private static final int TRACK = 0x80203028;
    private static final int RADAR_RANGE = 64;
    private static final int RADAR_RADIUS = 26;
    private static final double SECTOR = 120.0;
    private static final int SCREEN_BEZEL = 4;
    private static final int SCREEN_CHAMFER = 10;
    private static final int SCANLINE_STEP = 3;
    private static final int BEZEL = 0xF0080A09;
    private static final int FRAME = 0x9070B080;
    private static final int SCANLINE = 0x12000000;
    private static final int PROBE_TINT = 0x30A01010;
    private static final int PROBE_TEXT = 0xFFFF9A88;
    private static final int PROBE_DIM = 0xFFC07468;
    private static final float PROBE_SWITCH_TICKS = 18.0f;
    private static final int ARM_TINT = 0x2860A040;
    private static final int ARM_TEXT = 0xFFC8F0A0;
    private static final int ARM_DIM = 0xFF88B070;

    private PilotHud() {
    }

    public static void register(RegisterGuiLayersEvent event) {
        event.registerAboveAll(WotwMod.id("pilot"), PilotHud::render);
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        TripodEntity tripod = PilotClient.piloted();
        if (tripod == null || mc.player == null || mc.options.hideGui || !WotwClientConfig.PILOT_HUD.get()) {
            return;
        }
        Font font = mc.font;
        int w = g.guiWidth();
        int h = g.guiHeight();
        float time = PilotClient.linkedTicks() + delta.getGameTimeDeltaPartialTick(true);
        if (ProbeView.arm()) {
            arm(g, font, tripod, w, h, ProbeView.ticks() + delta.getGameTimeDeltaPartialTick(true));
            return;
        }
        if (ProbeView.active()) {
            probe(g, font, tripod, w, h, ProbeView.ticks() + delta.getGameTimeDeltaPartialTick(true));
            return;
        }

        if (mc.options.getCameraType().isFirstPerson()) {
            screen(g, w, h, time);
        } else {
            vignette(g, w, h);
        }
        heading(g, font, mc.player.getYRot(), tripod.yBodyRot, w / 2, 6);
        reticle(g, font, tripod, mc.player, w / 2, h / 2, time);
        hull(g, font, tripod, 8, h - 46);
        weapons(g, font, tripod, w - 8, h - 58);
        sense(g, font, tripod, mc.player, w - 8 - RADAR_RADIUS, 40);
        small(g, font, Component.translatable(KEY_CONTROLS).getString(), w / 2, h - 10, FAINT, 0);
        if (time > LINK_SHOW_FROM && time < LINK_SHOW_TO) {
            float a = Math.min(1.0f, (time - LINK_SHOW_FROM) / 10.0f) * Math.min(1.0f, (LINK_SHOW_TO - time) / 15.0f);
            small(g, font, Component.translatable(KEY_LINK).getString(), 8, 8, alpha(GREEN, a), -1);
        }
        lids(g, w, h, time);
    }

    /** Веки: в первые тики связи экран закрыт и открывается от центра. */
    private static void lids(GuiGraphics g, int w, int h, float time) {
        if (time >= LID_TICKS) {
            return;
        }
        float t = time / LID_TICKS;
        float open = t * t * (3.0f - 2.0f * t);
        int cover = Math.round(h * 0.5f * (1.0f - open));
        g.fill(0, 0, w, cover, 0xFF000000);
        g.fill(0, h - cover, w, h, 0xFF000000);
        g.fillGradient(0, cover, w, cover + 12, 0xC0000000, 0x00000000);
        g.fillGradient(0, h - cover - 12, w, h - cover, 0x00000000, 0xC0000000);
    }

    /**
     * Экран кабины: вид из машины — изображение на мониторе, как в кабине робота.
     * Тёмный скошенный бортик по краю, уголки рамки, тонкая кайма и строки развёртки.
     */
    private static void screen(GuiGraphics g, int w, int h, float time) {
        int bezel = SCREEN_BEZEL;
        g.fill(0, 0, w, bezel, BEZEL);
        g.fill(0, h - bezel, w, h, BEZEL);
        g.fill(0, bezel, bezel, h - bezel, BEZEL);
        g.fill(w - bezel, bezel, w, h - bezel, BEZEL);
        // Скосы углов бортика
        for (int i = 0; i < SCREEN_CHAMFER; i++) {
            g.fill(bezel, bezel + i, bezel + SCREEN_CHAMFER - i, bezel + i + 1, BEZEL);
            g.fill(w - bezel - SCREEN_CHAMFER + i, bezel + i, w - bezel, bezel + i + 1, BEZEL);
            g.fill(bezel, h - bezel - i - 1, bezel + SCREEN_CHAMFER - i, h - bezel - i, BEZEL);
            g.fill(w - bezel - SCREEN_CHAMFER + i, h - bezel - i - 1, w - bezel, h - bezel - i, BEZEL);
        }
        // Кайма экрана
        g.fill(bezel + SCREEN_CHAMFER, bezel, w - bezel - SCREEN_CHAMFER, bezel + 1, FRAME);
        g.fill(bezel + SCREEN_CHAMFER, h - bezel - 1, w - bezel - SCREEN_CHAMFER, h - bezel, FRAME);
        g.fill(bezel, bezel + SCREEN_CHAMFER, bezel + 1, h - bezel - SCREEN_CHAMFER, FRAME);
        g.fill(w - bezel - 1, bezel + SCREEN_CHAMFER, w - bezel, h - bezel - SCREEN_CHAMFER, FRAME);
        // Строки развёртки, медленно ползущие вниз
        int offset = (int) (time * 0.5f) % SCANLINE_STEP;
        for (int y = bezel + offset; y < h - bezel; y += SCANLINE_STEP) {
            g.fill(bezel, y, w - bezel, y + 1, SCANLINE);
        }
        g.fillGradient(bezel, bezel, w - bezel, bezel + 24, 0x50061008, 0x00061008);
        g.fillGradient(bezel, h - bezel - 30, w - bezel, h - bezel, 0x00061008, 0x60061008);
    }

    /**
     * Вид из камеры: красноватое стекло, строки развёртки и затемнённые края, дистанция до
     * машины и высота над полом, фонарь, строка клавиш. При переходе — помехи и надпись.
     */
    private static void probe(GuiGraphics g, Font font, TripodEntity tripod, int w, int h, float time) {
        g.fill(0, 0, w, h, PROBE_TINT);
        for (int y = 0; y < h; y += SCANLINE_STEP) {
            g.fill(0, y, w, y + 1, SCANLINE);
        }
        g.fillGradient(0, 0, w, h / 5, 0xA0100000, 0x00100000);
        g.fillGradient(0, h - h / 5, w, h, 0x00100000, 0xA0100000);
        g.fill(0, 0, w / 14, h, 0x50100000);
        g.fill(w - w / 14, 0, w, h, 0x50100000);
        int cx = w / 2;
        int cy = h / 2;
        g.fill(cx - 6, cy, cx - 2, cy + 1, PROBE_TEXT);
        g.fill(cx + 3, cy, cx + 7, cy + 1, PROBE_TEXT);
        g.fill(cx, cy - 6, cx + 1, cy - 2, PROBE_TEXT);
        g.fill(cx, cy + 3, cx + 1, cy + 7, PROBE_TEXT);

        Vec3 at = tripod.probePosition(1.0f);
        int range = WotwConfig.CAMERA_RANGE.get();
        double distance = Math.sqrt(at.subtract(tripod.position()).horizontalDistanceSqr());
        int y = 10;
        small(g, font, Component.translatable(KEY_PROBE_TITLE).getString(), 10, y, PROBE_TEXT, -1);
        small(g, font, Component.translatable(KEY_PROBE_RANGE, String.format("%.1f", distance), range).getString(),
                10, y + 10, distance > range - 2 ? AMBER : PROBE_DIM, -1);
        bar(g, 10, y + 20, 60, 2, (float) Math.min(1.0, distance / range), distance > range - 2 ? AMBER : PROBE_TEXT);
        small(g, font, Component.translatable(KEY_PROBE_HEIGHT,
                String.format("%.1f", at.y - groundBelow(tripod, at))).getString(), 10, y + 26, PROBE_DIM, -1);
        boolean lamp = tripod.probeLamp();
        small(g, font, Component.translatable(lamp ? KEY_PROBE_LAMP_ON : KEY_PROBE_LAMP_OFF).getString(), w - 10, y,
                lamp ? AMBER : PROBE_DIM, 1);
        small(g, font, Component.translatable(KEY_PROBE_CONTROLS).getString(), cx, h - 10, PROBE_DIM, 0);
        if (time < PROBE_SWITCH_TICKS) {
            noise(g, w, h, time);
        }
    }

    /**
     * Вид с ручного щупальца: зеленоватое стекло, дистанция и высота, кто висит на
     * щупальце, полоса выламывания блока, клетка и строка клавиш.
     */
    private static void arm(GuiGraphics g, Font font, TripodEntity tripod, int w, int h, float time) {
        g.fill(0, 0, w, h, ARM_TINT);
        for (int y = 0; y < h; y += SCANLINE_STEP) {
            g.fill(0, y, w, y + 1, SCANLINE);
        }
        g.fillGradient(0, 0, w, h / 6, 0x90081008, 0x00081008);
        g.fillGradient(0, h - h / 6, w, h, 0x00081008, 0x90081008);
        int cx = w / 2;
        int cy = h / 2;
        // Прицел клешни: три зубца к центру
        g.fill(cx - 7, cy - 4, cx - 3, cy - 3, ARM_TEXT);
        g.fill(cx + 4, cy - 4, cx + 8, cy - 3, ARM_TEXT);
        g.fill(cx, cy + 4, cx + 1, cy + 8, ARM_TEXT);

        Vec3 at = tripod.armPosition(1.0f);
        int range = WotwConfig.CAMERA_RANGE.get();
        double distance = Math.sqrt(at.subtract(tripod.position()).horizontalDistanceSqr());
        int y = 10;
        small(g, font, Component.translatable(KEY_ARM_TITLE).getString(), 10, y, ARM_TEXT, -1);
        small(g, font, Component.translatable(KEY_PROBE_RANGE, String.format("%.1f", distance), range).getString(),
                10, y + 10, distance > range - 2 ? AMBER : ARM_DIM, -1);
        bar(g, 10, y + 20, 60, 2, (float) Math.min(1.0, distance / range), distance > range - 2 ? AMBER : ARM_TEXT);
        small(g, font, Component.translatable(KEY_PROBE_HEIGHT,
                String.format("%.1f", at.y - groundBelow(tripod, at))).getString(), 10, y + 26, ARM_DIM, -1);
        Entity held = tripod.level().getEntity(tripod.armHeldId());
        String holding = held == null ? Component.translatable(KEY_ARM_EMPTY).getString()
                : Component.translatable(KEY_ARM_HOLDING, held.getDisplayName()).getString();
        small(g, font, holding, w - 10, y, held == null ? ARM_DIM : AMBER, 1);
        small(g, font, Component.translatable(KEY_CAGE, tripod.cageCount(), WotwConfig.CAGE_CAPACITY.get())
                .getString(), w - 10, y + 10, ARM_DIM, 1);
        float progress = tripod.armBreakProgress();
        if (progress > 0.0f) {
            small(g, font, Component.translatable(KEY_ARM_BREAKING).getString(), cx, cy + 14, AMBER, 0);
            bar(g, cx - 30, cy + 24, 60, 2, progress, AMBER);
        }
        small(g, font, Component.translatable(KEY_ARM_CONTROLS).getString(), cx, h - 10, ARM_DIM, 0);
        if (time < PROBE_SWITCH_TICKS) {
            noise(g, w, h, time);
        }
    }

    /** Помехи переключения на камеру: полосы шума гаснут за PROBE_SWITCH_TICKS. */
    private static void noise(GuiGraphics g, int w, int h, float time) {
        float fade = 1.0f - time / PROBE_SWITCH_TICKS;
        g.fill(0, 0, w, h, alpha(0xFF000000, fade * 0.85f));
        long seed = (long) (time * 7);
        Random random = new Random(seed);
        for (int i = 0; i < 90; i++) {
            int y = random.nextInt(h);
            int x = random.nextInt(w);
            int len = 20 + random.nextInt(w / 3);
            int grey = 120 + random.nextInt(120);
            g.fill(x, y, Math.min(w, x + len), y + 1 + random.nextInt(2),
                    alpha(0xFF000000 | grey << 16 | grey << 8 | grey, fade));
        }
        Font font = Minecraft.getInstance().font;
        small(g, font, Component.translatable(KEY_PROBE_SWITCH).getString(), w / 2, h / 2 - 20,
                alpha(PROBE_TEXT, Math.min(1.0f, fade * 2.0f)), 0);
    }

    private static double groundBelow(TripodEntity tripod, Vec3 at) {
        HitResult hit = tripod.level().clip(new ClipContext(at, at.subtract(0.0, 24.0, 0.0), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, tripod));
        return hit.getType() == HitResult.Type.MISS ? at.y - 24.0 : hit.getLocation().y;
    }

    private static void vignette(GuiGraphics g, int w, int h) {
        g.fillGradient(0, 0, w, 30, 0x60061008, 0x00061008);
        g.fillGradient(0, h - 40, w, h, 0x00061008, 0x80061008);
    }

    /** Лента курса: деления через 15°, буквы сторон света, засечка корпуса. */
    private static void heading(GuiGraphics g, Font font, float viewYaw, float bodyYaw, int cx, int top) {
        int half = 90;
        g.fill(cx - half, top + 9, cx + half, top + 10, FAINT);
        int first = (int) Math.ceil((viewYaw - 60.0f) / 15.0f) * 15;
        for (int mark = first; mark <= viewYaw + 60.0f; mark += 15) {
            int x = cx + Math.round((mark - viewYaw) * half / 60.0f);
            boolean cardinal = Math.floorMod(mark, 90) == 0;
            int tick = cardinal ? 5 : 2;
            g.fill(x, top + 9 - tick, x + 1, top + 9, DIM);
            if (cardinal) {
                small(g, font, compass(mark), x, top, GREEN, 0);
            }
        }
        int body = Math.round(Mth.wrapDegrees(bodyYaw - viewYaw) * half / 60.0f);
        if (Math.abs(body) <= half) {
            g.fill(cx + body - 1, top + 11, cx + body + 2, top + 13, AMBER);
        }
        g.fill(cx, top + 6, cx + 1, top + 12, GREEN);
    }

    private static String compass(int yaw) {
        return switch (Math.floorMod(yaw, 360)) {
            case 0 -> "S";
            case 90 -> "W";
            case 180 -> "N";
            default -> "E";
        };
    }

    /** Кольцевой прицел: цвет по состоянию луча; «вне сектора», если колпак не довернуть. */
    private static void reticle(GuiGraphics g, Font font, TripodEntity tripod, Player player, int cx, int cy,
                                float time) {
        HeatRay.State beam = tripod.beamState();
        int colour = beam == HeatRay.State.FIRING ? RED
                : beam == HeatRay.State.CHARGING ? alpha(GREEN, 0.6f + 0.4f * Mth.sin(time * 0.8f)) : GREEN;
        int radius = beam == HeatRay.State.FIRING ? 7 : 9;
        for (int i = 0; i < 32; i++) {
            if (i % 8 == 0) {
                continue;
            }
            double a = Math.PI * 2 * i / 32;
            int x = cx + (int) Math.round(Math.cos(a) * radius);
            int y = cy + (int) Math.round(Math.sin(a) * radius);
            g.fill(x, y, x + 1, y + 1, colour);
        }
        g.fill(cx, cy, cx + 1, cy + 1, colour);
        g.fill(cx - radius - 4, cy, cx - radius - 1, cy + 1, colour);
        g.fill(cx + radius + 2, cy, cx + radius + 5, cy + 1, colour);
        double off = Math.abs(Mth.wrapDegrees(player.getYRot() - tripod.yBodyRot));
        if (off > SECTOR) {
            small(g, font, Component.translatable(KEY_ANGLE).getString(), cx, cy + 16, RED, 0);
        }
    }

    private static void hull(GuiGraphics g, Font font, TripodEntity tripod, int x, int y) {
        float health = Mth.clamp(tripod.getHealth() / tripod.getMaxHealth(), 0.0f, 1.0f);
        small(g, font, Component.translatable(KEY_HULL).getString() + "  " + Math.round(health * 100) + "%", x, y,
                GREEN, -1);
        bar(g, x, y + 9, 84, 3, health, health < 0.3f ? RED : GREEN);
        small(g, font, Component.translatable(KEY_LEGS).getString(), x, y + 17, DIM, -1);
        for (int i = 0; i < TripodGeometry.LEGS; i++) {
            float leg = Mth.clamp(tripod.legHealthRatio(i), 0.0f, 1.0f);
            bar(g, x + i * 30, y + 26, 24, 2, leg, leg <= 0.0f ? RED : leg < 0.35f ? AMBER : GREEN);
        }
    }

    /** Оружие: выбранное отмечено, у него статус; ниже клетка. */
    private static void weapons(GuiGraphics g, Font font, TripodEntity tripod, int right, int y) {
        TripodPilot.Weapon selected = PilotClient.weapon();
        int line = 0;
        for (TripodPilot.Weapon weapon : TripodPilot.Weapon.values()) {
            boolean on = weapon == selected;
            String name = Component.translatable(switch (weapon) {
                case RAY -> KEY_RAY;
                case SMOKE -> KEY_SMOKE;
                case TENTACLE -> KEY_TENTACLE;
                case CAMERA -> KEY_CAMERA;
                case ARM -> KEY_ARM;
            }).getString();
            String text = on ? "▸ " + name + "  " + status(tripod, weapon) : name;
            small(g, font, text, right, y + line * 9, on ? statusColour(tripod, weapon) : DIM, 1);
            line++;
        }
        small(g, font, Component.translatable(KEY_CAGE, tripod.cageCount(), 4).getString(), right, y + line * 9 + 4,
                DIM, 1);
    }

    private static String status(TripodEntity tripod, TripodPilot.Weapon weapon) {
        String key = switch (weapon) {
            case RAY -> tripod.isRayBroken() ? KEY_BROKEN : switch (tripod.beamState()) {
                case CHARGING -> KEY_CHARGING;
                case FIRING -> KEY_FIRING;
                case IDLE -> KEY_READY;
            };
            case SMOKE -> tripod.smokeCooldown() > 0 ? KEY_COOLING : KEY_READY;
            case TENTACLE -> tripod.grabPhase() == TentacleGrab.Phase.IDLE ? KEY_READY : KEY_REACHING;
            case CAMERA -> switch (tripod.probeState()) {
                case STOWED, LOWERING -> KEY_DEPLOYING;
                case ACTIVE -> KEY_LINKED;
                case RETRACTING -> KEY_STOWING;
            };
            case ARM -> switch (tripod.armState()) {
                case STOWED, LOWERING -> KEY_DEPLOYING;
                case ACTIVE -> tripod.armHeldId() >= 0 ? KEY_CARRYING : KEY_LINKED;
                case RETRACTING -> KEY_STOWING;
            };
        };
        return Component.translatable(key).getString();
    }

    private static int statusColour(TripodEntity tripod, TripodPilot.Weapon weapon) {
        if (weapon == TripodPilot.Weapon.RAY && tripod.isRayBroken()) {
            return RED;
        }
        if (weapon == TripodPilot.Weapon.RAY && tripod.beamState() == HeatRay.State.FIRING) {
            return RED;
        }
        if (weapon == TripodPilot.Weapon.SMOKE && tripod.smokeCooldown() > 0) {
            return AMBER;
        }
        return GREEN;
    }

    /** Признаки жизни: число живых в 64 блоках и радар относительно взгляда пилота. */
    private static void sense(GuiGraphics g, Font font, TripodEntity tripod, Player player, int cx, int cy) {
        AABB area = tripod.getBoundingBox().inflate(RADAR_RANGE, 32, RADAR_RANGE);
        var living = tripod.level().getEntitiesOfClass(LivingEntity.class, area,
                e -> e.isAlive() && e != tripod && e.getVehicle() != tripod);
        small(g, font, Component.translatable(KEY_LIFE, living.size()).getString(), cx + RADAR_RADIUS,
                cy - RADAR_RADIUS - 12, living.isEmpty() ? DIM : AMBER, 1);
        for (int i = 0; i < 48; i++) {
            double a = Math.PI * 2 * i / 48;
            int x = cx + (int) Math.round(Math.cos(a) * RADAR_RADIUS);
            int y = cy + (int) Math.round(Math.sin(a) * RADAR_RADIUS);
            g.fill(x, y, x + 1, y + 1, FAINT);
        }
        g.fill(cx, cy, cx + 1, cy + 1, GREEN);
        float yaw = player.getYRot() * Mth.DEG_TO_RAD;
        Vec3 centre = tripod.position();
        for (LivingEntity e : living) {
            double dx = e.getX() - centre.x;
            double dz = e.getZ() - centre.z;
            // Вверх радара — куда смотрит пилот
            double right = -dx * Math.cos(yaw) - dz * Math.sin(yaw);
            double ahead = -dx * Math.sin(yaw) + dz * Math.cos(yaw);
            double scale = RADAR_RADIUS / (double) RADAR_RANGE;
            int x = cx + (int) Math.round(-right * scale);
            int y = cy - (int) Math.round(ahead * scale);
            if ((x - cx) * (x - cx) + (y - cy) * (y - cy) <= RADAR_RADIUS * RADAR_RADIUS) {
                g.fill(x - 1, y - 1, x + 1, y + 1, e instanceof Player ? RED : AMBER);
            }
        }
    }

    private static void bar(GuiGraphics g, int x, int y, int width, int height, float value, int colour) {
        g.fill(x, y, x + width, y + height, TRACK);
        g.fill(x, y, x + Math.round(width * value), y + height, colour);
    }

    /** Мелкий текст; align: -1 слева, 0 по центру, 1 справа от x. */
    private static void small(GuiGraphics g, Font font, String text, int x, int y, int colour, int align) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0.0f);
        g.pose().scale(SMALL, SMALL, 1.0f);
        int width = font.width(text);
        int dx = align < 0 ? 0 : align == 0 ? -width / 2 : -width;
        g.drawString(font, text, dx, 0, colour, true);
        g.pose().popPose();
    }

    private static int alpha(int argb, float a) {
        int base = (argb >>> 24) & 0xFF;
        return (Math.round(base * Mth.clamp(a, 0.0f, 1.0f)) << 24) | (argb & 0xFFFFFF);
    }
}
