package ru.ban.wotw.client.particle;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.BaseAshSmokeParticle;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.SimpleParticleType;

/** Тяжёлый клуб чёрного дыма: почти не поднимается, медленно оседает. */
public class BlackSmokeParticle extends BaseAshSmokeParticle {
    private static final float SIZE = 3.5f;
    private static final float DARKNESS = 0.08f;
    private static final int LIFETIME = 60;
    private static final float GRAVITY = 0.004f;

    protected BlackSmokeParticle(ClientLevel level, double x, double y, double z, double dx, double dy, double dz,
                                 SpriteSet sprites) {
        super(level, x, y, z, 0.1f, 0.02f, 0.1f, dx, dy, dz, SIZE, sprites, DARKNESS, LIFETIME, GRAVITY, true);
    }

    public record Provider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z,
                                       double dx, double dy, double dz) {
            return new BlackSmokeParticle(level, x, y, z, dx, dy, dz, sprites);
        }
    }
}
