package ru.ban.wotw.client.sound;

import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.world.phys.Vec3;
import ru.ban.wotw.WotwSounds;
import ru.ban.wotw.entity.TripodEntity;
import ru.ban.wotw.weapon.HeatRay;

/** Гудение луча: звучит у дула, пока машина стреляет. */
public final class HeatRayLoopSound extends AbstractTickableSoundInstance {
    private final TripodEntity tripod;

    public HeatRayLoopSound(TripodEntity tripod) {
        super(WotwSounds.HEAT_RAY_LOOP.get(), tripod.getSoundSource(), SoundInstance.createUnseededRandom());
        this.tripod = tripod;
        this.looping = true;
        this.delay = 0;
        this.volume = 1.0f;
        moveToMuzzle();
    }

    @Override
    public void tick() {
        if (tripod.isRemoved() || tripod.beamState() != HeatRay.State.FIRING) {
            stop();
            return;
        }
        moveToMuzzle();
    }

    private void moveToMuzzle() {
        Vec3 muzzle = tripod.muzzle();
        x = muzzle.x;
        y = muzzle.y;
        z = muzzle.z;
    }
}
