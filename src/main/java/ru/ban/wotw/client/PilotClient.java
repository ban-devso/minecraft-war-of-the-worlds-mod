package ru.ban.wotw.client;

import org.lwjgl.glfw.GLFW;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.CalculateDetachedCameraDistanceEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.network.PacketDistributor;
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
            VanillaGuiLayers.HOTBAR, VanillaGuiLayers.PLAYER_HEALTH, VanillaGuiLayers.FOOD_LEVEL,
            VanillaGuiLayers.EXPERIENCE_BAR, VanillaGuiLayers.EXPERIENCE_LEVEL, VanillaGuiLayers.ARMOR_LEVEL,
            VanillaGuiLayers.AIR_LEVEL, VanillaGuiLayers.CROSSHAIR, VanillaGuiLayers.VEHICLE_HEALTH,
            VanillaGuiLayers.JUMP_METER, VanillaGuiLayers.SELECTED_ITEM_NAME);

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
    static void onTick(ClientTickEvent.Post event) {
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
        PacketDistributor.sendToServer(new PilotInputPayload((short) buttons, (byte) weapon));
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
        if (piloted() != null && event.getScrollDeltaY() != 0.0) {
            cycleWeapon(event.getScrollDeltaY() > 0 ? -1 : 1);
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

    @SubscribeEvent
    static void onCameraDistance(CalculateDetachedCameraDistanceEvent event) {
        if (piloted() != null) {
            event.setDistance(WotwClientConfig.THIRD_PERSON_DISTANCE.get().floatValue());
        }
    }

    @SubscribeEvent
    static void onLayer(RenderGuiLayerEvent.Pre event) {
        if (piloted() != null && WotwClientConfig.PILOT_HUD.get() && HIDDEN_LAYERS.contains(event.getName())) {
            event.setCanceled(true);
        }
    }
}
