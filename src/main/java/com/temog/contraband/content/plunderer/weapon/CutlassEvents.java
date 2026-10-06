package com.temog.contraband.content.plunderer.weapon;

import com.temog.contraband.config.ContrabandConfig;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

/** Backstab (passive, players and mobs holding a cutlass) and removal of cutlass-granted invisibility on a hit. */
public final class CutlassEvents {
    private CutlassEvents() {}

    private static final String BACKSTAB_KEY = "ctb_backstab_tick";

    public static void onLivingHurt(LivingHurtEvent event) {
        DamageSource source = event.getSource();
        if (!(source.getEntity() instanceof LivingEntity attacker)) return;
        if (!(attacker.getMainHandItem().getItem() instanceof PlundererCutlassItem)) return;
        if (attacker.level().isClientSide || !(attacker.level() instanceof ServerLevel level)) return;
        if (source.getDirectEntity() != source.getEntity()) return;   // melee only, no projectiles
        LivingEntity target = event.getEntity();

        // a cutlass hit ends the invisibility Shadow Step granted (exact signature: no icon, no particles, not ambient)
        MobEffectInstance invis = attacker.getEffect(MobEffects.INVISIBILITY);
        if (invis != null && !invis.isVisible() && !invis.showIcon() && !invis.isAmbient()) {
            attacker.removeEffect(MobEffects.INVISIBILITY);
        }

        // weapons_enabled governs the player's cutlass abilities; the Captain's backstab is not tied to it
        if (attacker instanceof Player && !ContrabandConfig.Plunderer.WEAPONS_ENABLED.get()) return;
        if (!CutlassCombat.isBehind(attacker, target)) return;
        long now = level.getGameTime();
        var data = attacker.getPersistentData();
        long last = data.getLong(BACKSTAB_KEY);
        if (data.contains(BACKSTAB_KEY) && last <= now && now - last < 20) return;   // last > now: stale, treat as expired
        data.putLong(BACKSTAB_KEY, now);

        event.setAmount(event.getAmount() * CutlassCombat.BACKSTAB_MULTIPLIER);
        level.sendParticles(ParticleTypes.CRIT, target.getX(), target.getY() + 1.0, target.getZ(), 12, 0.3, 0.4, 0.3, 0.2);
        level.sendParticles(ParticleTypes.SMOKE, target.getX(), target.getY() + 1.0, target.getZ(), 4, 0.3, 0.4, 0.3, 0.02);
        level.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.PLAYER_ATTACK_CRIT,
                SoundSource.PLAYERS, 1.0F, 1.2F);
    }
}
