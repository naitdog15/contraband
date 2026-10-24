// New (plunderer v2, lord lane). Particle and sound compositions for the Plunderlord and the shadow step.
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.content.plunderer.PlundererEntity;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.particles.DustColorTransitionOptions;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Particles: Astra lord-vfx, 2026-10 (E1 delayed rows collapsed to tick 0; E4 episode detected here).
 * Sounds: Astra lord-sfx, 2026-10 (CaptainSounds; the vanilla events are only the not-yet-registered fallback).
 * No decoy-only effect outside spawn (E2) and pop (E3). All methods are server side.
 */
public final class CaptainFx {
    private static final Vector3f POWDER = new Vector3f(0.314F, 0.337F, 0.337F);
    private static final Vector3f IRON = new Vector3f(0.584F, 0.608F, 0.608F);
    private static final Vector3f SALT = new Vector3f(0.898F, 0.875F, 0.788F);
    private static final Vector3f GOLD = new Vector3f(0.894F, 0.741F, 0.376F);
    private static final Vector3f TEAL = new Vector3f(0.090F, 0.275F, 0.294F);
    /** Matches the existing hand telegraph. */
    private static final Vector3f VIOLET = new Vector3f(0.550F, 0.200F, 0.900F);

    private static final DustColorTransitionOptions SHIMMER_35 = new DustColorTransitionOptions(VIOLET, TEAL, 0.35F);
    private static final DustColorTransitionOptions SHIMMER_40 = new DustColorTransitionOptions(VIOLET, TEAL, 0.40F);
    private static final DustColorTransitionOptions SHIMMER_45 = new DustColorTransitionOptions(VIOLET, TEAL, 0.45F);
    private static final DustParticleOptions POWDER_30 = new DustParticleOptions(POWDER, 0.30F);
    private static final DustParticleOptions POWDER_50 = new DustParticleOptions(POWDER, 0.50F);
    private static final DustParticleOptions POWDER_55 = new DustParticleOptions(POWDER, 0.55F);
    private static final DustParticleOptions POWDER_60 = new DustParticleOptions(POWDER, 0.60F);
    private static final DustParticleOptions SALT_30 = new DustParticleOptions(SALT, 0.30F);
    private static final DustParticleOptions SALT_35 = new DustParticleOptions(SALT, 0.35F);
    private static final DustParticleOptions GOLD_35 = new DustParticleOptions(GOLD, 0.35F);
    private static final DustParticleOptions IRON_35 = new DustParticleOptions(IRON, 0.35F);

    /** Per-captain invisible-tell state {lastTick, episodeStart, spent}; main thread only. */
    private static final Map<PlundererEntity, int[]> TELL = new WeakHashMap<>();

    private CaptainFx() {}

    public static void mirageCast(ServerLevel level, PlundererEntity c) {
        double x = c.getX(), y = c.getY(), z = c.getZ();
        level.sendParticles(SHIMMER_40, x, y + 0.65, z, 5, 0.22, 0.06, 0.22, 0.0);
        level.sendParticles(SHIMMER_40, x, y + 1.20, z, 5, 0.24, 0.06, 0.24, 0.0);
        level.sendParticles(SHIMMER_40, x, y + 1.75, z, 4, 0.20, 0.05, 0.20, 0.0);
        CaptainSounds.play(level, x, y, z, CaptainSounds.CLOAK, SoundEvents.ILLUSIONER_PREPARE_MIRROR, SoundSource.HOSTILE, 0.9F, pitch(level));
    }

    public static void decoyMaterialize(ServerLevel level, Vec3 feet) {
        level.sendParticles(POWDER_50, feet.x, feet.y + 0.12, feet.z, 5, 0.20, 0.04, 0.20, 0.0);
        level.sendParticles(SHIMMER_35, feet.x, feet.y + 0.22, feet.z, 3, 0.17, 0.07, 0.17, 0.0);
        CaptainSounds.play(level, feet.x, feet.y, feet.z, CaptainSounds.MATERIALIZE, SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.HOSTILE, 0.6F, pitch(level));
    }

    public static void decoyPop(ServerLevel level, Vec3 feet) {
        level.sendParticles(SHIMMER_45, feet.x, feet.y + 1.05, feet.z, 7, 0.22, 0.22, 0.22, 0.012);
        level.sendParticles(SHIMMER_35, feet.x, feet.y + 1.65, feet.z, 3, 0.16, 0.09, 0.16, 0.008);
        CaptainSounds.play(level, feet.x, feet.y, feet.z, CaptainSounds.DECOY_POP, SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.HOSTILE, 0.7F, pitch(level));
    }

    /** Called every server tick while he is mirage-invisible (never otherwise); at most one fleck per episode. */
    public static void invisibleTell(ServerLevel level, PlundererEntity c) {
        int now = c.tickCount;
        int[] s = TELL.get(c);
        if (s == null || s[0] != now - 1) { // a gap in calls = he was visible = new episode
            s = new int[] {now, now, 0};
            TELL.put(c, s);
        }
        s[0] = now;
        int elapsed = now - s[1];
        if (s[2] != 0 || elapsed <= 0 || elapsed % 8 != 0 || level.getRandom().nextBoolean()) return;
        s[2] = 1; // at most one fleck per invisibility episode (Astra E4)
        level.sendParticles(POWDER_30, c.getX(), c.getY() + 0.65, c.getZ(), 1, 0.18, 0.08, 0.18, 0.0);
    }

    public static void decloak(ServerLevel level, PlundererEntity c) {
        double x = c.getX(), y = c.getY(), z = c.getZ();
        level.sendParticles(SHIMMER_35, x, y + 1.20, z, 6, 0.23, 0.16, 0.23, 0.0);
        level.sendParticles(SALT_30, x, y + 1.55, z, 2, 0.18, 0.06, 0.18, 0.0);
        CaptainSounds.play(level, x, y, z, CaptainSounds.DECLOAK, SoundEvents.ILLUSIONER_PREPARE_BLINDNESS, SoundSource.HOSTILE, 1.0F, pitch(level));
    }

    /** Feet-Y burst with sound at both ends of a blink (E6). */
    public static void blinkBurst(ServerLevel level, double x, double y, double z, SoundSource source) {
        level.sendParticles(POWDER_60, x, y + 0.55, z, 7, 0.22, 0.16, 0.22, 0.010);
        level.sendParticles(POWDER_55, x, y + 1.05, z, 4, 0.18, 0.14, 0.18, 0.008);
        level.sendParticles(SALT_35, x, y + 0.18, z, 3, 0.22, 0.05, 0.22, 0.012);
        level.sendParticles(GOLD_35, x, y + 0.85, z, 1, 0.14, 0.10, 0.14, 0.008);
        level.sendParticles(IRON_35, x, y + 1.00, z, 1, 0.16, 0.12, 0.16, 0.008);
        CaptainSounds.play(level, x, y, z, CaptainSounds.SHADOW_STEP, SoundEvents.ENDERMAN_TELEPORT, source, 0.7F, pitch(level));
    }

    /** Astra lord-sfx playback: 0.9-1.1 for every event. */
    private static float pitch(ServerLevel level) {
        return 0.9F + level.getRandom().nextFloat() * 0.2F;
    }
}
