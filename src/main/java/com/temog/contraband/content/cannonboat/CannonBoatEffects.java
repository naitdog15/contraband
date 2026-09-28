// Ported from Supplementaries 3.1.43 common/block/blocks/CannonBlock.java:318-419 (triggerEvent,
// playIgniteEffects, playFiringEffects, spawnSmokeTrail, spawnDustRing) (Supplementaries Team License 1.5;
// redistribution permitted by the owner, see README credits). PoseStack (client-only) is replaced by
// org.joml.Matrix4f so this stays common-safe: push = new Matrix4f(m), translate/rotateY/rotateX post-multiply
// exactly like PoseStack.mulPose(Axis.YP/XP...), transform(new Vector4f(...)). Only Level.addParticle and
// Level.playLocalSound are used, both no-ops on the server; handleEntityEvent only runs client-side anyway.
// B1 translation spec s3.3.
package com.temog.contraband.content.cannonboat;

import net.mehvahdjukaar.moonlight.api.util.math.MthUtils;
import net.mehvahdjukaar.supplementaries.reg.ModParticles;
import net.mehvahdjukaar.supplementaries.reg.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

public final class CannonBoatEffects {
    private CannonBoatEffects() {}

    /** CannonBlock.java:323-329: cannon-centre transform in block-cannon ("tile") convention. */
    private static Matrix4f pose(CannonBoatEntity boat) {
        Vec3 c = boat.cannonPosition(1f);
        float worldYaw = boat.getViewYRot(1f) + boat.getAimYawLocal(1f);
        float pitch = boat.getAimPitch(1f);
        return new Matrix4f().translation((float) c.x, (float) c.y + 1 / 16f, (float) c.z)
                .rotateY(-CannonBoatAim.tileYaw(worldYaw) * Mth.DEG_TO_RAD)
                .rotateX(CannonBoatAim.tilePitch(pitch) * Mth.DEG_TO_RAD)
                .translate(0, 0, -1.4f);
    }

    /** CannonBlock.java:343-353. */
    public static void playIgnite(CannonBoatEntity boat) {
        Level level = boat.level();
        Vec3 c = boat.cannonPosition(1f);
        Matrix4f m = pose(boat);
        Vector4f p = m.transform(new Vector4f(0, 0, 1.75f, 1));

        level.addParticle(ParticleTypes.FLAME, p.x, p.y, p.z, 0, 0, 0);
        level.playLocalSound(c.x, c.y, c.z, ModSounds.CANNON_IGNITE.get(), boat.getSoundSource(), 0.6f,
                1.2f + level.getRandom().nextFloat() * 0.2f, false);
    }

    /** CannonBlock.java:355-369. */
    public static void playFire(CannonBoatEntity boat) {
        Level level = boat.level();
        Vec3 c = boat.cannonPosition(1f);
        float worldYaw = boat.getViewYRot(1f) + boat.getAimYawLocal(1f);
        float pitch = boat.getAimPitch(1f);
        float tileYaw = CannonBoatAim.tileYaw(worldYaw);
        float tilePitch = CannonBoatAim.tilePitch(pitch);
        int power = boat.getPowerLevel();

        // particle factory offsets to the muzzle itself (CannonFireParticle.java:164-171)
        level.addParticle(ModParticles.CANNON_FIRE_PARTICLE.get(), c.x, c.y, c.z,
                tilePitch * Mth.DEG_TO_RAD, -tileYaw * Mth.DEG_TO_RAD, 0);

        Matrix4f m = pose(boat);
        RandomSource ran = level.getRandom();
        spawnDustRing(level, m);
        spawnSmokeTrail(level, m, ran);

        // power from 1 to 4
        float soundPitch = 1.3f - power * 0.1f;
        float soundVolume = 2f + power * 0.6f;
        level.playLocalSound(c.x, c.y, c.z, ModSounds.CANNON_FIRE.get(), boat.getSoundSource(), soundVolume, soundPitch, false);
    }

    /** CannonBlock.java:371-390. */
    private static void spawnSmokeTrail(Level level, Matrix4f m, RandomSource ran) {
        int smokeCount = 40;
        for (int i = 0; i < smokeCount; i++) {
            Vector4f speed = new Matrix4f(m).transform(new Vector4f(0, 0, -MthUtils.nextWeighted(ran, 0.5f, 1, 0.06f), 0));

            float aperture = 0.5f;
            Matrix4f local = new Matrix4f(m).translate(-aperture / 2 + ran.nextFloat() * aperture,
                    -aperture / 2 + ran.nextFloat() * aperture, 0);
            Vector4f p = local.transform(new Vector4f(0, 0, 1, 1));

            level.addParticle(ParticleTypes.SMOKE, p.x, p.y, p.z, speed.x, speed.y, speed.z);
        }
    }

    /** CannonBlock.java:392-419. */
    private static void spawnDustRing(Level level, Matrix4f m) {
        Vector4f p = new Matrix4f(m).transform(new Vector4f(0, 0, 1, 1));

        int dustCount = 16;
        for (int i = 0; i < dustCount; i++) {
            Matrix4f local = new Matrix4f(m)
                    .rotateY(90f * Mth.DEG_TO_RAD)
                    .rotateX(380f * i / dustCount * Mth.DEG_TO_RAD);
            Vector4f speed = local.transform(new Vector4f(0, 0, 0.05f, 0));
            level.addParticle(ModParticles.BOMB_SMOKE_PARTICLE.get(), p.x, p.y, p.z, speed.x, speed.y, speed.z);
        }
    }
}
