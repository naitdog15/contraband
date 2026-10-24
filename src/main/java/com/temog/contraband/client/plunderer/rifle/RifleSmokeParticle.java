package com.temog.contraband.client.plunderer.rifle;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;

// Four-frame warm grey powder smoke. Sprites and numbers are from the Astra particle brief; untested in-game.
public class RifleSmokeParticle extends TextureSheetParticle {

    private static final float[] SMOKE_ALPHA = {0.88F, 0.88F, 0.80F, 0.66F, 0.46F, 0.26F, 0.10F, 0.03F};

    private final SpriteSet sprites;

    private RifleSmokeParticle(ClientLevel level, double x, double y, double z, double xd, double yd, double zd, SpriteSet sprites) {
        // 4-arg super: the 7-arg Particle constructor adds random jitter and +0.1 y to the velocity.
        super(level, x, y, z);
        this.sprites = sprites;
        this.xd = xd;
        this.yd = yd;
        this.zd = zd;
        this.lifetime = 8;
        this.gravity = 0;
        this.friction = 0.90F;
        this.hasPhysics = false;
        this.rCol = this.gCol = this.bCol = 1.0F;
        this.quadSize = 0.10F;
        this.alpha = 0.88F;
        this.setSprite(sprites.get(0, 3));
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.removed) {
            // clamped: the last tick runs at age == lifetime (8 / 2 = 4 would index past the 4 frames)
            this.setSprite(this.sprites.get(Math.min(this.age / 2, 3), 3));
            this.quadSize = 0.10F + 0.008F * this.age;
            this.alpha = SMOKE_ALPHA[Math.min(this.age, SMOKE_ALPHA.length - 1)];
        }
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    public static class Provider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;

        public Provider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(SimpleParticleType t, ClientLevel l, double x, double y, double z, double xd, double yd, double zd) {
            return new RifleSmokeParticle(l, x, y, z, xd, yd, zd, sprites);
        }
    }
}
