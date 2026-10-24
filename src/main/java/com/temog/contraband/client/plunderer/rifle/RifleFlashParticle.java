package com.temog.contraband.client.plunderer.rifle;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;

// Three-frame muzzle / pan flash. Sprites and numbers are from the Astra particle brief; untested in-game.
public class RifleFlashParticle extends TextureSheetParticle {

    private static final float[] FLASH_ALPHA = {1.00F, 0.80F, 0.35F};

    private final SpriteSet sprites;

    private RifleFlashParticle(ClientLevel level, double x, double y, double z, double xd, double yd, double zd, SpriteSet sprites) {
        // 4-arg super: the 7-arg Particle constructor adds random jitter and +0.1 y to the velocity.
        super(level, x, y, z);
        this.sprites = sprites;
        this.xd = xd;
        this.yd = yd;
        this.zd = zd;
        this.lifetime = 3;
        this.gravity = 0;
        this.friction = 1.0F;
        this.hasPhysics = false;
        this.rCol = this.gCol = this.bCol = 1.0F;
        this.quadSize = 0.12F;
        this.alpha = 1.0F;
        this.setSprite(sprites.get(0, 2));
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.removed) {
            // explicit frames: setSpriteFromAge maps age * (n - 1) / lifetime and would skip F2. Clamped: the particle
            // still ticks once at age == lifetime (Particle.tick checks age++ >= lifetime), and SpriteSet.get does not clamp.
            this.setSprite(this.sprites.get(Math.min(this.age, 2), 2));
            this.quadSize = 0.12F - 0.015F * this.age;
            this.alpha = FLASH_ALPHA[Math.min(this.age, FLASH_ALPHA.length - 1)];
        }
    }

    @Override
    protected int getLightColor(float partialTick) {
        return 15728880;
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
            return new RifleFlashParticle(l, x, y, z, xd, yd, zd, sprites);
        }
    }
}
