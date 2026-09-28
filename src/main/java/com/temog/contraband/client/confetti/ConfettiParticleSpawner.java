// E3, s3.12. Port of Supplementaries 3.9.9 common/network/ClientReceivers.java:261-292 (spawnConfettiParticles /
// makeConfettiParticle) + 3.1.43 common/network/ClientReceivers.java:283-300 (randomizeVector / findOrthogonalVector,
// verbatim, identical between versions). Called from ClientPacketHandlers.confettiBurst and (locally) from
// ConfettiPopperUse's own hand-use path.
package com.temog.contraband.client.confetti;

import com.temog.contraband.content.confetti.ConfettiBurstPacket;
import com.temog.contraband.content.confetti.ConfettiRegistry;
import com.temog.contraband.content.confetti.DyedParticleOptions;
import net.mehvahdjukaar.supplementaries.reg.ModParticles;
import net.mehvahdjukaar.supplementaries.reg.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public final class ConfettiParticleSpawner {
    private ConfettiParticleSpawner() {}

    public static void spawn(ConfettiBurstPacket msg) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;

        RandomSource ran = level.random;
        float spread = 0.1f;
        Vec3 dir = msg.dir();
        Vec3 pos = msg.pos();
        float scale = msg.scale();

        for (int j = 0; j < 60; ++j) {
            Vector3f v = randomizeVector(ran, dir, spread).mul(scale * Mth.nextFloat(ran, 0.3f, 0.7f));
            ParticleOptions p = pick(ran, msg.colors());
            level.addParticle(p, pos.x, pos.y, pos.z, v.x, v.y, v.z);
        }

        level.playLocalSound(pos.x, pos.y, pos.z, ModSounds.CONFETTI_POPPER.get(), SoundSource.PLAYERS,
                1.0f, ran.nextFloat() * 0.2F + 0.8F, false);
    }

    // makeConfettiParticle
    private static ParticleOptions pick(RandomSource ran, int[] colors) {
        boolean streamer = ran.nextInt(6) == 0;
        if (colors.length == 0) {
            return streamer ? ModParticles.STREAMER_PARTICLE.get() : ModParticles.CONFETTI_PARTICLE.get();
        }
        int color = colors[ran.nextInt(colors.length)];
        return new DyedParticleOptions(
                streamer ? ConfettiRegistry.STREAMER_DYED.get() : ConfettiRegistry.CONFETTI_DYED.get(), color);
    }

    // 3.1.43 ClientReceivers.java:283-291, verbatim.
    private static Vector3f randomizeVector(RandomSource random, Vec3 mean, float spread) {
        Vector3f facing = mean.toVector3f();
        Vector3f ort = findOrthogonalVector(facing);
        ort.rotateAxis(random.nextFloat() * Mth.TWO_PI, facing.x, facing.y, facing.z);
        ort.mul((float) (random.nextGaussian() * spread));

        facing.add(ort).normalize();
        return facing;
    }

    // 3.1.43 ClientReceivers.java:294-300, verbatim.
    private static Vector3f findOrthogonalVector(Vector3f v) {
        if (Math.abs(v.x) > Math.abs(v.y)) {
            return new Vector3f(-v.z, 0, v.x).normalize();
        } else {
            return new Vector3f(0, v.z, -v.y).normalize();
        }
    }
}
