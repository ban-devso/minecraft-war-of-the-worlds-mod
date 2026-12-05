package ru.ban.wotw.entity;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import ru.ban.wotw.entity.tripod.TripodGeometry;

/**
 * Управление машиной пилотом (сервер). Ход и прыжок приходят штатным вводом
 * пассажира, кнопки оружия и выбранное оружие — пакетом PilotInputPayload каждый тик.
 * W — идти туда, куда смотрит пилот; ЛКМ — огонь выбранным оружием;
 * пробел — «улла»; G — открыть клетку.
 */
public final class TripodPilot {
    public enum Weapon {
        RAY, SMOKE, TENTACLE
    }

    public static final int BUTTON_FIRE = 1;
    public static final int BUTTON_CAGE = 2;

    private static final double AIM_RANGE = 128.0;
    private static final int SMOKE_COOLDOWN = 60;
    private static final int HORN_COOLDOWN = 60;
    private static final double GRAB_NEAR_AIM = 6.0;
    private static final int RAY_HOLD_TICKS = 3;

    private final TripodEntity tripod;
    private int buttons;
    private int previous;
    private Weapon weapon = Weapon.RAY;
    private Vec3 aim;
    private boolean wasJumping;
    private int hornReadyTick;

    TripodPilot(TripodEntity tripod) {
        this.tripod = tripod;
    }

    public void receive(int buttons, int weaponIndex) {
        this.buttons = buttons;
        Weapon[] all = Weapon.values();
        this.weapon = all[Math.floorMod(weaponIndex, all.length)];
    }

    public Weapon weapon() {
        return weapon;
    }

    /** Точка, куда смотрит пилот из колпака: блок или существо до 128 блоков. */
    public Vec3 aimPoint() {
        return aim;
    }

    /** W — шаг к направлению взгляда (корпус доворачивает), S — медленно назад. */
    Vec3 steer(Vec3 base, Player pilot) {
        float throttle = pilot.zza;
        if (Math.abs(throttle) < 0.01f) {
            return Vec3.ZERO;
        }
        float targetYaw = throttle > 0 ? pilot.getYRot() : tripod.getYRot();
        return tripod.drive(base, targetYaw, throttle > 0 ? 1.0 : -0.4);
    }

    void tick(ServerLevel level, Player pilot) {
        aim = lookPoint(level, pilot);
        boolean fire = (buttons & BUTTON_FIRE) != 0;
        boolean firePressed = fire && (previous & BUTTON_FIRE) == 0;
        boolean cagePressed = (buttons & BUTTON_CAGE) != 0 && (previous & BUTTON_CAGE) == 0;
        previous = buttons;

        switch (weapon) {
            case RAY -> {
                if (fire && !tripod.isRayBroken()) {
                    tripod.heatRay().aimAt(aim, RAY_HOLD_TICKS);
                }
            }
            case SMOKE -> {
                if (firePressed && tripod.smokeCooldown() == 0) {
                    tripod.launchSmoke(aim);
                    tripod.startSmokeCooldown(SMOKE_COOLDOWN);
                }
            }
            case TENTACLE -> {
                if (firePressed) {
                    grabNear(level, pilot);
                }
            }
        }
        if (cagePressed) {
            tripod.grab().releasePrisoners();
        }
        boolean jumping = pilot.jumping;
        if (jumping && !wasJumping && tripod.tickCount >= hornReadyTick) {
            hornReadyTick = tripod.tickCount + HORN_COOLDOWN;
            tripod.hoot();
        }
        wasJumping = jumping;
    }

    private Vec3 lookPoint(ServerLevel level, Player pilot) {
        Vec3 from = tripod.position().add(0.0, TripodGeometry.EYE_HEIGHT, 0.0);
        Vec3 to = from.add(pilot.getViewVector(1.0f).scale(AIM_RANGE));
        HitResult block = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                tripod));
        Vec3 end = block.getType() == HitResult.Type.MISS ? to : block.getLocation();
        EntityHitResult entity = ProjectileUtil.getEntityHitResult(level, tripod, from, end,
                new AABB(from, end).inflate(1.0), e -> e.isAlive() && e.isPickable() && !isOwn(e));
        return entity != null ? entity.getLocation() : end;
    }

    private boolean isOwn(Entity e) {
        return e == tripod || e instanceof TripodPart part && part.getParent() == tripod || e.getVehicle() == tripod;
    }

    /** Щупальце хватает живое, ближайшее к точке прицела. */
    private void grabNear(ServerLevel level, Player pilot) {
        LivingEntity best = null;
        double bestDistance = GRAB_NEAR_AIM * GRAB_NEAR_AIM;
        for (LivingEntity candidate : level.getEntitiesOfClass(LivingEntity.class,
                new AABB(aim, aim).inflate(GRAB_NEAR_AIM), e -> e.isAlive() && !isOwn(e) && e != pilot)) {
            double distance = candidate.distanceToSqr(aim);
            if (distance < bestDistance && tripod.grab().canGrab(candidate)) {
                best = candidate;
                bestDistance = distance;
            }
        }
        if (best != null) {
            tripod.grab().start(best);
        }
    }
}
