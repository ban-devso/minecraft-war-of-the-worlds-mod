package ru.ban.wotw.client;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.client.event.ViewportEvent;
import ru.ban.wotw.WotwMod;
import ru.ban.wotw.WotwParticles;
import ru.ban.wotw.WotwSounds;
import ru.ban.wotw.client.sound.HeatRayLoopSound;
import ru.ban.wotw.config.WotwClientConfig;
import ru.ban.wotw.entity.CylinderEntity;
import ru.ban.wotw.entity.TripodEntity;
import ru.ban.wotw.entity.tripod.TripodFall;
import ru.ban.wotw.entity.tripod.TripodGeometry;
import ru.ban.wotw.weapon.HeatRay;

/**
 * Оформление триножника на клиенте по синхронизированному состоянию:
 * звон и пыль при постановке стопы, пар из суставов, тряска камеры, звуки луча.
 * На сервере ничего не считается и в сеть не шлётся.
 */
@EventBusSubscriber(modid = WotwMod.MODID, value = Dist.CLIENT)
public final class TripodClientEffects {
    private static final Map<TripodEntity, State> STATES = new WeakHashMap<>();
    private static final Map<CylinderEntity, CylinderEntity.State> CYLINDERS = new WeakHashMap<>();
    private static final double IMPACT_SHAKE_RADIUS = 192.0;
    private static final float IMPACT_SHAKE = 5.0f;

    private static final double SHAKE_RADIUS = 48.0;
    private static final float SHAKE_DECAY = 0.82f;
    private static final float SHAKE_PITCH_DEG = 1.4f;
    private static final float SHAKE_ROLL_DEG = 0.9f;
    private static final int DUST_PARTICLES = 14;
    private static final double DUST_RADIUS = 1.6;
    private static final int LANDING_JETS = 6;
    private static final int LIFT_JETS = 4;
    private static final float WALK_WISP_CHANCE = 0.25f;
    private static final double VENT_RISE = 0.6;

    private static final double CRASH_SHAKE_RADIUS = 96.0;
    private static final float CRASH_SHAKE = 3.0f;
    private static final float WRECK_SMOKE_CHANCE = 0.3f;
    private static final float WRECK_SPARK_CHANCE = 0.05f;

    private static float shake;

    private TripodClientEffects() {
    }

    private static final class State {
        int stepLeg = -1;
        boolean crashed;
        HeatRay.State beam = HeatRay.State.IDLE;
        int beamSince;
        HeatRayLoopSound loop;
    }

    /** В Forge 1.20.1 нет события тика сущности: обходим машины и цилиндры уровня после его тика. */
    @SubscribeEvent
    static void onLevelTick(TickEvent.ClientTickEvent event) {
        ClientLevel level = Minecraft.getInstance().level;
        if (event.phase != TickEvent.Phase.END || level == null || Minecraft.getInstance().isPaused()) {
            return;
        }
        for (Entity entity : level.entitiesForRendering()) {
            if (entity instanceof CylinderEntity cylinder) {
                tickCylinder(cylinder);
            } else if (entity instanceof TripodEntity tripod) {
                tickTripod(level, tripod);
            }
        }
    }

    private static void tickTripod(ClientLevel level, TripodEntity tripod) {
        State state = STATES.computeIfAbsent(tripod, t -> new State());
        if (tripod.isDowned()) {
            tickDowned(level, tripod, state);
            return;
        }
        state.crashed = false;
        if (tripod.isLifeless()) {
            return;
        }
        tickSteps(level, tripod, state);
        tickBeam(tripod, state);
    }

    /** Удар цилиндра о землю трясёт всё вокруг. */
    private static void tickCylinder(CylinderEntity cylinder) {
        CylinderEntity.State previous = CYLINDERS.put(cylinder, cylinder.state());
        if (previous == CylinderEntity.State.FALLING && cylinder.state() == CylinderEntity.State.COOLING) {
            kickCamera(cylinder.position(), IMPACT_SHAKE_RADIUS, IMPACT_SHAKE);
        }
    }

    /** Сбитая машина: в момент удара о землю — тряска; потом дымит и искрит колпак. */
    private static void tickDowned(ClientLevel level, TripodEntity tripod, State state) {
        float fall = tripod.fallProgress(0.0f);
        Vec3 dir = tripod.fallDirection();
        Vec3 hood = TripodFall.apply(tripod.position().add(0.0, TripodGeometry.EYE_HEIGHT, 0.0),
                tripod.fallPivot(tripod.position()), dir, fall);
        if (fall >= 1.0f && !state.crashed) {
            state.crashed = true;
            kickCamera(hood, CRASH_SHAKE_RADIUS, CRASH_SHAKE);
        }
        RandomSource random = level.random;
        if (fall >= 1.0f && random.nextFloat() < WRECK_SMOKE_CHANCE) {
            level.addAlwaysVisibleParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, true,
                    hood.x + random.nextGaussian(), hood.y + 1.0, hood.z + random.nextGaussian(), 0.0, 0.05, 0.0);
        }
        if (fall >= 1.0f && random.nextFloat() < WRECK_SPARK_CHANCE) {
            level.addParticle(ParticleTypes.LAVA, hood.x + random.nextGaussian() * 2, hood.y,
                    hood.z + random.nextGaussian() * 2, 0.0, 0.0, 0.0);
        }
    }

    private static void tickSteps(ClientLevel level, TripodEntity tripod, State state) {
        int leg = tripod.steppingLeg();
        if (leg != state.stepLeg) {
            if (state.stepLeg >= 0) {
                land(level, tripod, state.stepLeg);
            }
            if (leg >= 0) {
                liftOff(level, tripod, leg);
            }
            state.stepLeg = leg;
        }
        if (leg >= 0 && steamEnabled() && level.random.nextFloat() < WALK_WISP_CHANCE) {
            jet(level, tripod, kneeVent(tripod, leg), leg, 1, 0.05);
        }
    }

    private static void land(ClientLevel level, TripodEntity tripod, int leg) {
        Vec3 foot = tripod.footPosition(leg, 1.0f);
        RandomSource random = level.random;
        level.playLocalSound(foot.x, foot.y, foot.z, WotwSounds.TRIPOD_STEP.get(), tripod.getSoundSource(),
                1.0f, 0.85f + random.nextFloat() * 0.3f, false);
        Vec3 knee = kneeVent(tripod, leg);
        level.playLocalSound(knee.x, knee.y, knee.z, WotwSounds.TRIPOD_STEAM.get(), tripod.getSoundSource(),
                0.7f, 0.9f + random.nextFloat() * 0.2f, false);
        dust(level, foot);
        if (steamEnabled()) {
            jet(level, tripod, knee, leg, LANDING_JETS, 0.18);
            jet(level, tripod, hipVent(tripod, leg), leg, LANDING_JETS / 2, 0.12);
        }
        kickCamera(foot, SHAKE_RADIUS, 1.0f);
    }

    private static void liftOff(ClientLevel level, TripodEntity tripod, int leg) {
        if (!steamEnabled()) {
            return;
        }
        Vec3 hip = hipVent(tripod, leg);
        level.playLocalSound(hip.x, hip.y, hip.z, WotwSounds.TRIPOD_STEAM.get(), tripod.getSoundSource(),
                0.5f, 1.1f + level.random.nextFloat() * 0.2f, false);
        jet(level, tripod, hip, leg, LIFT_JETS, 0.15);
    }

    /** Струи пара бьют из сустава наружу по ноге и вверх. */
    private static void jet(ClientLevel level, TripodEntity tripod, Vec3 from, int leg, int count, double speed) {
        Vec3 out = TripodGeometry.legDirection(leg, tripod.yBodyRot);
        RandomSource random = level.random;
        for (int i = 0; i < count; i++) {
            double s = speed * (0.6 + random.nextDouble() * 0.8);
            level.addParticle(WotwParticles.STEAM.get(), true, from.x, from.y, from.z,
                    out.x * s + random.nextGaussian() * 0.04,
                    s * 0.6 + random.nextDouble() * 0.05,
                    out.z * s + random.nextGaussian() * 0.04);
        }
    }

    private static void dust(ClientLevel level, Vec3 foot) {
        BlockPos below = BlockPos.containing(foot.x, foot.y - 0.5, foot.z);
        BlockState ground = level.getBlockState(below);
        if (ground.isAir()) {
            return;
        }
        BlockParticleOption particle = new BlockParticleOption(ParticleTypes.BLOCK, ground);
        RandomSource random = level.random;
        for (int i = 0; i < DUST_PARTICLES; i++) {
            double angle = random.nextDouble() * Mth.TWO_PI;
            double r = DUST_RADIUS * (0.5 + random.nextDouble() * 0.5);
            double cx = Math.cos(angle);
            double cz = Math.sin(angle);
            level.addParticle(particle, foot.x + cx * r, foot.y + 0.1, foot.z + cz * r,
                    cx * 0.25, 0.15 + random.nextDouble() * 0.2, cz * 0.25);
        }
        level.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, foot.x, foot.y + 0.3, foot.z, 0.0, 0.02, 0.0);
    }

    private static Vec3 kneeVent(TripodEntity tripod, int leg) {
        return tripod.kneePosition(leg).add(0.0, VENT_RISE, 0.0);
    }

    private static Vec3 hipVent(TripodEntity tripod, int leg) {
        return TripodGeometry.hip(tripod.position(), leg, tripod.yBodyRot).add(0.0, VENT_RISE, 0.0);
    }

    private static boolean steamEnabled() {
        return WotwClientConfig.STEAM_PARTICLES.get();
    }

    private static void kickCamera(Vec3 source, double radius, float power) {
        Player player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        double distance = player.position().distanceTo(source);
        if (distance >= radius) {
            return;
        }
        double falloff = 1.0 - distance / radius;
        shake = Math.max(shake, (float) (falloff * falloff * power * WotwClientConfig.CAMERA_SHAKE.get()));
    }

    private static void tickBeam(TripodEntity tripod, State state) {
        HeatRay.State beam = tripod.beamState();
        if (beam != state.beam && beam == HeatRay.State.CHARGING) {
            Vec3 muzzle = tripod.muzzle();
            tripod.level().playLocalSound(muzzle.x, muzzle.y, muzzle.z, WotwSounds.HEAT_RAY_CHARGE.get(),
                    tripod.getSoundSource(), 1.0f, 1.0f, false);
        }
        if (beam == HeatRay.State.FIRING && (state.loop == null || state.loop.isStopped())) {
            state.loop = new HeatRayLoopSound(tripod);
            Minecraft.getInstance().getSoundManager().play(state.loop);
        }
        if (beam != state.beam) {
            state.beam = beam;
            state.beamSince = tripod.tickCount;
        }
    }

    /** Сколько тиков луч в текущем состоянии (зарядка, огонь); для анимации. */
    public static float beamStateAge(TripodEntity tripod, float partialTick) {
        State state = STATES.get(tripod);
        if (state == null || state.beam != tripod.beamState()) {
            return 0.0f;
        }
        return tripod.tickCount - state.beamSince + partialTick;
    }

    @SubscribeEvent
    static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        shake = shake < 1.0e-3f ? 0.0f : shake * SHAKE_DECAY;
    }

    @SubscribeEvent
    static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (shake <= 0.0f) {
            return;
        }
        float time = (float) (event.getPartialTick() + (Minecraft.getInstance().player != null
                ? Minecraft.getInstance().player.tickCount : 0));
        event.setPitch(event.getPitch() + shake * SHAKE_PITCH_DEG * Mth.sin(time * 2.7f));
        event.setRoll(event.getRoll() + shake * SHAKE_ROLL_DEG * Mth.sin(time * 3.3f + 1.0f));
    }
}
