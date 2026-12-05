package ru.ban.wotw.client.particle;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;

/** Струя пара из сустава: вылетает с начальной скоростью, тормозит, всплывает и тает. */
public class SteamParticle extends TextureSheetParticle {
    private static final float START_SIZE = 0.9f;
    private static final float GROWTH = 3.0f;
    private static final float START_ALPHA = 0.55f;
    private static final int MIN_LIFETIME = 22;
    private static final int LIFETIME_SPREAD = 18;

    private final SpriteSet sprites;
    private final float startSize;

    protected SteamParticle(ClientLevel level, double x, double y, double z, double dx, double dy, double dz,
                            SpriteSet sprites) {
        super(level, x, y, z, 0.0, 0.0, 0.0);
        this.sprites = sprites;
        this.xd = dx;
        this.yd = dy;
        this.zd = dz;
        this.friction = 0.88f;
        this.gravity = -0.03f;
        this.hasPhysics = false;
        this.lifetime = MIN_LIFETIME + random.nextInt(LIFETIME_SPREAD);
        this.startSize = START_SIZE * (0.8f + random.nextFloat() * 0.4f);
        this.quadSize = startSize;
        float tint = 0.85f + random.nextFloat() * 0.1f;
        setColor(0.78f * tint, 0.95f * tint, 0.8f * tint);
        this.alpha = START_ALPHA;
        setSpriteFromAge(sprites);
    }

    @Override
    public void tick() {
        super.tick();
        float t = (float) age / lifetime;
        quadSize = startSize * (1.0f + GROWTH * Mth.sqrt(t));
        alpha = START_ALPHA * (1.0f - t) * (1.0f - t);
        setSpriteFromAge(sprites);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    public record Provider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z,
                                       double dx, double dy, double dz) {
            return new SteamParticle(level, x, y, z, dx, dy, dz, sprites);
        }
    }
}
