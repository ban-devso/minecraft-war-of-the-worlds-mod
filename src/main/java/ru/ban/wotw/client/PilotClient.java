package ru.ban.wotw.client;

import org.lwjgl.glfw.GLFW;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraft.client.Camera;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import ru.ban.wotw.network.WotwNetwork;
import ru.ban.wotw.WotwMod;
import ru.ban.wotw.config.WotwClientConfig;
import ru.ban.wotw.entity.TripodEntity;
import ru.ban.wotw.entity.TripodPilot;
import ru.ban.wotw.network.PilotInputPayload;

import java.util.Set;

/**
 * Пилот на клиенте: как в референсе — W идти туда, куда смотришь, ЛКМ огонь
 * выбранным оружием, ПКМ/колесо — смена оружия, пробел — «улла», Shift — выход;
 * плюс G — открыть клетку и V — вид из колпака / третье лицо. Штатный HUD прячется.
 * С камерой WASD и мышь водят её, пробел/Shift — выше/ниже, ЛКМ — фонарь; ручное
 * щупальце водится так же, ЛКМ — схватить/бросить или выламывать, R — в клетку.
 */
@EventBusSubscriber(modid = WotwMod.MODID, value = Dist.CLIENT)
public final class PilotClient {
    public static final String CATEGORY = "key.categories.wotw";
    public static final KeyMapping CAGE = new KeyMapping("key.wotw.cage", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_G, CATEGORY);
    public static final KeyMapping VIEW = new KeyMapping("key.wotw.view", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_V, CATEGORY);
    public static final KeyMapping ARM_TO_CAGE = new KeyMapping("key.wotw.arm_to_cage", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_R, CATEGORY);

    private static final Set<ResourceLocation> HIDDEN_LAYERS = Set.of(
            VanillaGuiOverlay.HOTBAR.id(), VanillaGuiOverlay.PLAYER_HEALTH.id(), VanillaGuiOverlay.FOOD_LEVEL.id(),
            VanillaGuiOverlay.EXPERIENCE_BAR.id(), VanillaGuiOverlay.ARMOR_LEVEL.id(),
            VanillaGuiOverlay.AIR_LEVEL.id(), VanillaGuiOverlay.CROSSHAIR.id(), VanillaGuiOverlay.MOUNT_HEALTH.id(),
            VanillaGuiOverlay.JUMP_BAR.id(), VanillaGuiOverlay.ITEM_NAME.id());

    private static final double VANILLA_CAMERA_DISTANCE = 4.0;

    private static int weapon;
    private static int linkedTicks;
    private static boolean cageQueued;
    private static boolean stowQueued;

    private PilotClient() {
    }

    public static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(CAGE);
        event.register(VIEW);
        event.register(ARM_TO_CAGE);
    }

    /** Машина, которой сейчас управляет этот игрок, иначе null. */
    public static TripodEntity piloted() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null && player.getVehicle() instanceof TripodEntity tripod && tripod.isPilot(player)) {
            return tripod;
        }
        return null;
    }

    public static TripodPilot.Weapon weapon() {
        return TripodPilot.Weapon.values()[weapon];
    }

    /** Сколько тиков длится связь: для анимации век и надписей. */
    public static int linkedTicks() {
        return linkedTicks;
    }

    @SubscribeEvent
    static void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        TripodEntity tripod = piloted();
        if (tripod == null) {
            // Новая посадка начинается с луча, а не с оружия прошлого раза
            linkedTicks = 0;
            weapon = 0;
            return;
        }
        linkedTicks++;
        while (CAGE.consumeClick()) {
            cageQueued = true;
        }
        while (ARM_TO_CAGE.consumeClick()) {
            stowQueued = true;
        }
        while (VIEW.consumeClick()) {
            if (ProbeView.active()) {
                continue;
            }
            mc.options.setCameraType(mc.options.getCameraType().isFirstPerson()
                    ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
        }
        int buttons = 0;
        if (mc.options.keyAttack.isDown() && mc.screen == null) {
            buttons |= TripodPilot.BUTTON_FIRE;
        }
        if (cageQueued) {
            buttons |= TripodPilot.BUTTON_CAGE;
            cageQueued = false;
        }
        if (stowQueued) {
            buttons |= TripodPilot.BUTTON_STOW;
            stowQueued = false;
        }
        if (weapon().steersTip() && mc.screen == null) {
            if (mc.options.keyJump.isDown()) {
                buttons |= TripodPilot.BUTTON_RISE;
            }
            if (mc.options.keyShift.isDown()) {
                buttons |= TripodPilot.BUTTON_SINK;
            }
            buttons |= mc.options.keyUp.isDown() ? TripodPilot.BUTTON_FORWARD : 0;
            buttons |= mc.options.keyDown.isDown() ? TripodPilot.BUTTON_BACK : 0;
            buttons |= mc.options.keyLeft.isDown() ? TripodPilot.BUTTON_LEFT : 0;
            buttons |= mc.options.keyRight.isDown() ? TripodPilot.BUTTON_RIGHT : 0;
        }
        WotwNetwork.sendToServer(new PilotInputPayload((short) buttons, (byte) weapon));
    }

    private static void cycleWeapon(int step) {
        weapon = Math.floorMod(weapon + step, TripodPilot.Weapon.values().length);
    }

    /** ЛКМ и ПКМ пилота — оружие машины, а не удар рукой и не использование предмета. */
    @SubscribeEvent
    static void onInteraction(InputEvent.InteractionKeyMappingTriggered event) {
        if (piloted() != null) {
            if (event.isUseItem()) {
                cycleWeapon(1);
            }
            event.setSwingHand(false);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    static void onScroll(InputEvent.MouseScrollingEvent event) {
        if (piloted() != null && event.getScrollDelta() != 0.0) {
            cycleWeapon(event.getScrollDelta() > 0 ? -1 : 1);
            event.setCanceled(true);
        }
    }

    /** Пленников в клетке пилот из кабины не видит: клетка за спиной, экран их не показывает. */
    @SubscribeEvent
    static void onRenderLiving(RenderLivingEvent.Pre<?, ?> event) {
        TripodEntity tripod = piloted();
        Minecraft mc = Minecraft.getInstance();
        if (tripod != null && event.getEntity().getVehicle() == tripod && !tripod.isPilot(event.getEntity())
                && mc.options.getCameraType().isFirstPerson() && mc.getCameraEntity() == mc.player) {
            event.setCanceled(true);
        }
    }

    /** Руки пилота в кадре нет: он смотрит глазами машины. */
    @SubscribeEvent
    static void onHand(RenderHandEvent event) {
        if (piloted() != null) {
            event.setCanceled(true);
        }
    }

    /**
     * Третье лицо пилота — далеко за машиной. В 1.20.1 нет события дальности камеры: камера
     * уже отъехала на штатные 4 блока, отодвигаем её дальше с той же проверкой стен.
     */
    @SubscribeEvent
    static void onCameraDistance(ViewportEvent.ComputeCameraAngles event) {
        Camera camera = event.getCamera();
        if (piloted() == null || !camera.isDetached()) {
            return;
        }
        double extra = WotwClientConfig.THIRD_PERSON_DISTANCE.get() - VANILLA_CAMERA_DISTANCE;
        if (extra > 0.0) {
            camera.move(-camera.getMaxZoom(extra), 0.0, 0.0);
        }
    }

    @SubscribeEvent
    static void onLayer(RenderGuiOverlayEvent.Pre event) {
        if (piloted() != null && WotwClientConfig.PILOT_HUD.get()
                && HIDDEN_LAYERS.contains(event.getOverlay().id())) {
            event.setCanceled(true);
        }
    }
}
