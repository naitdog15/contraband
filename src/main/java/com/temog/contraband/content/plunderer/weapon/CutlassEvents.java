package com.temog.contraband.content.plunderer.weapon;

import com.temog.contraband.config.ContrabandConfig;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import org.joml.Vector3f;

/** Backstab (passive, players and mobs holding a cutlass, melee only, once per hit with a 10 tick per-attacker lockout) and removal of cutlass-granted invisibility on a hit. */
public final class CutlassEvents {
    private CutlassEvents() {}

    private static final String BACKSTAB_KEY = "ctb_backstab_tick";

    // backstab feedback (Astra, cutlass-backstab-feedback): gold + pale steel dust out of the target's back, new sound
    private static final double FX_BACK_OFFSET = 0.22;
    private static final double FX_HEIGHT = 0.62;   // fraction of target height
    private static final DustParticleOptions GOLD_DUST =
            new DustParticleOptions(new Vector3f(0xE8 / 255F, 0xB8 / 255F, 0x4A / 255F), 0.70F);
    private static final DustParticleOptions STEEL_DUST =
            new DustParticleOptions(new Vector3f(0xCD / 255F, 0xD3 / 255F, 0xD5 / 255F), 0.55F);
    private static final float SOUND_VOLUME = 0.75F;
    private static final float SOUND_PITCH = 1.0F;
    private static final float SOUND_PITCH_JITTER = 0.035F;

    public static void onLivingHurt(LivingHurtEvent event) {
        LivingEntity target = event.getEntity();
        if (!(target.level() instanceof ServerLevel level)) return;   // server only
        DamageSource source = event.getSource();
        // direct melee only: thorns, projectiles and explosions name the wielder too but are not cutlass hits
        if (!source.is(DamageTypes.PLAYER_ATTACK) && !source.is(DamageTypes.MOB_ATTACK)) return;
        if (!(source.getEntity() instanceof LivingEntity attacker) || source.getDirectEntity() != attacker) return;
        if (!(attacker.getMainHandItem().getItem() instanceof PlundererCutlassItem)) return;

        // a cutlass hit ends the invisibility Shadow Step granted (exact signature: no icon, no particles, not ambient)
        MobEffectInstance invis = attacker.getEffect(MobEffects.INVISIBILITY);
        if (invis != null && !invis.isVisible() && !invis.showIcon() && !invis.isAmbient()) {
            attacker.removeEffect(MobEffects.INVISIBILITY);
        }

        if (event.getAmount() <= 0) return;
        // weapons_enabled governs the player's cutlass abilities; the Captain's backstab is not tied to it
        if (attacker instanceof Player && !ContrabandConfig.Plunderer.WEAPONS_ENABLED.get()) return;
        if (!CutlassCombat.isBackstab(attacker, target)) return;
        long now = level.getGameTime();
        var data = attacker.getPersistentData();
        long last = data.getLong(BACKSTAB_KEY);
        if (data.contains(BACKSTAB_KEY) && last <= now && now - last < CutlassCombat.BACKSTAB_LOCKOUT_TICKS) return;   // last > now: stale
        data.putLong(BACKSTAB_KEY, now);

        event.setAmount(event.getAmount() * CutlassCombat.BACKSTAB_MULTIPLIER);
        feedback(level, attacker, target);
    }

    private static void feedback(ServerLevel level, LivingEntity attacker, LivingEntity target) {
        Vec3 at = target.position().add(CutlassCombat.backDirection(target).scale(FX_BACK_OFFSET));
        double y = target.getY() + FX_HEIGHT * target.getBbHeight();
        level.sendParticles(GOLD_DUST, at.x, y, at.z, 7, 0.13, 0.18, 0.13, 0.015);
        level.sendParticles(STEEL_DUST, at.x, y, at.z, 5, 0.10, 0.14, 0.10, 0.010);
        level.playSound(null, target.getX(), target.getY(), target.getZ(), PlundererWeaponRegistry.CUTLASS_BACKSTAB.get(),
                attacker instanceof Player ? SoundSource.PLAYERS : SoundSource.HOSTILE, SOUND_VOLUME,
                SOUND_PITCH + (level.random.nextFloat() - 0.5F) * 2F * SOUND_PITCH_JITTER);
    }
}
