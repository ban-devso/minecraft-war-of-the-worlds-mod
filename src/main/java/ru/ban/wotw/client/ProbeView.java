package ru.ban.wotw.client;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.client.event.ViewportEvent;
import ru.ban.wotw.WotwMod;
import ru.ban.wotw.entity.TripodEntity;
import ru.ban.wotw.entity.TripodPilot;
import ru.ban.wotw.weapon.TentacleTip;

/**
 * Вид с кончика щупальца: когда пилот выбрал камеру (или ручное щупальце) и кончик
 * лёг на землю, кадр переходит в него. Точка обзора — невидимый маркер перед линзой; поворачивает его
 * взгляд пилота (мышь крутит самого игрока, сидящего в колпаке).
 */
@EventBusSubscriber(modid = WotwMod.MODID, value = Dist.CLIENT)
public final class ProbeView {
    /** Обзор у линзы; ближе половины коробки камеры, иначе у стены кадр заглянет за неё. */
    private static final double LENS_OFFSET = 0.15;

    private static Marker eye;
    private static TripodEntity viewing;
    private static CameraType savedCamera;
    private static int ticks;
    private static boolean arm;

    private ProbeView() {
    }

    /** Кадр сейчас идёт из камеры этой машины. */
    public static boolean isViewing(TripodEntity tripod) {
        return eye != null && viewing == tripod && Minecraft.getInstance().getCameraEntity() == eye;
    }

    /** Кадр идёт с камеры этой машины (не с ручного щупальца). */
    public static boolean isViewingProbe(TripodEntity tripod) {
        return isViewing(tripod) && !arm;
    }

    /** Кадр идёт с ручного щупальца этой машины. */
    public static boolean isViewingArm(TripodEntity tripod) {
        return isViewing(tripod) && arm;
    }

    public static boolean active() {
        return eye != null && Minecraft.getInstance().getCameraEntity() == eye;
    }

    /** Кадр идёт с ручного щупальца, а не с камеры. */
    public static boolean arm() {
        return active() && arm;
    }

    /** Сколько тиков идёт передача с камеры: для эффекта переключения. */
    public static int ticks() {
        return ticks;
    }

    @SubscribeEvent
    static void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        TripodEntity tripod = PilotClient.piloted();
        TripodPilot.Weapon weapon = PilotClient.weapon();
        boolean ready = tripod != null && mc.player != null && mc.level != null;
        boolean wanted = ready && (weapon == TripodPilot.Weapon.CAMERA && tripod.probeState() == TentacleTip.State.ACTIVE
                || weapon == TripodPilot.Weapon.ARM && tripod.armState() == TentacleTip.State.ACTIVE);
        if (!wanted) {
            stop(mc);
            return;
        }
        boolean fromArm = weapon == TripodPilot.Weapon.ARM;
        if (eye == null || viewing != tripod || arm != fromArm) {
            arm = fromArm;
            start(mc, tripod);
        }
        ticks++;
        Vec3 at = lensPoint(tripod, 1.0f);
        eye.xo = eye.getX();
        eye.yo = eye.getY();
        eye.zo = eye.getZ();
        eye.setPos(at.x, at.y, at.z);
        eye.setYRot(mc.player.getYRot());
        eye.setXRot(mc.player.getXRot());
        eye.yRotO = mc.player.yRotO;
        eye.xRotO = mc.player.xRotO;
    }

    private static Vec3 lensPoint(TripodEntity tripod, float partialTick) {
        if (arm) {
            Vec3 look = Vec3.directionFromRotation(tripod.armPitch(), tripod.armYaw());
            return tripod.armPosition(partialTick).add(look.scale(LENS_OFFSET));
        }
        Vec3 look = Vec3.directionFromRotation(tripod.probePitch(), tripod.probeYaw());
        return tripod.probePosition(partialTick).add(look.scale(LENS_OFFSET));
    }

    private static void start(Minecraft mc, TripodEntity tripod) {
        boolean fromArm = arm;
        stop(mc);
        arm = fromArm;
        eye = new Marker(EntityType.MARKER, mc.level);
        Vec3 at = lensPoint(tripod, 1.0f);
        eye.setPos(at.x, at.y, at.z);
        eye.xo = at.x;
        eye.yo = at.y;
        eye.zo = at.z;
        viewing = tripod;
        ticks = 0;
        savedCamera = mc.options.getCameraType();
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.setCameraEntity(eye);
    }

    private static void stop(Minecraft mc) {
        if (eye == null) {
            return;
        }
        if (mc.getCameraEntity() == eye) {
            mc.setCameraEntity(mc.player);
        }
        if (savedCamera != null) {
            mc.options.setCameraType(savedCamera);
        }
        eye = null;
        viewing = null;
        savedCamera = null;
        ticks = 0;
    }

    /** Поворот кадра — сразу по мыши, без задержки тика. */
    @SubscribeEvent
    static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        Minecraft mc = Minecraft.getInstance();
        if (active() && mc.player != null) {
            float partialTick = (float) event.getPartialTick();
            event.setYaw(mc.player.getViewYRot(partialTick));
            event.setPitch(mc.player.getViewXRot(partialTick));
        }
    }
}
