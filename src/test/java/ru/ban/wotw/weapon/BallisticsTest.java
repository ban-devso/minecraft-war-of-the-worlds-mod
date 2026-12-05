package ru.ban.wotw.weapon;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

class BallisticsTest {
    private static final double GRAVITY = 0.05;
    private static final double DRAG = 0.99;

    @Test
    void canisterLandsOnTarget() {
        Vec3 from = new Vec3(0.0, 22.0, 0.0);
        for (Vec3 to : new Vec3[] {new Vec3(30, 0, 5), new Vec3(-50, -10, 20), new Vec3(8, 3, -8), new Vec3(70, 15, 0)}) {
            Vec3 v = Ballistics.launchVelocity(from, to, GRAVITY);
            Vec3 pos = from;
            for (int t = 0; t < Ballistics.flightTicks(from, to); t++) {
                pos = pos.add(v);
                v = v.scale(DRAG).subtract(0.0, GRAVITY, 0.0);
            }
            assertEquals(0.0, pos.distanceTo(to), 1.0e-6, "попадание в " + to);
        }
    }
}
