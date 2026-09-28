// A2c: server-owned lease claims on cannon mounts (Sol cannon boundary, review/sol-plan-review.md:98; A2c card
// item 3). Keyed by CannonMount.Id (B3). Server thread only: every caller (goal ticks, the Forge listeners below)
// runs there.
package com.temog.contraband.core.cannon;

import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class CannonClaimManager {
    private CannonClaimManager() {}

    /** A claim not renewed for this many ticks is free again (the goal renews every tick it drives the mount). */
    public static final int LEASE_TICKS = 40;
    private static final int PURGE_INTERVAL = 100;

    private record Claim(UUID holder, long expiresAt) {}

    private static final Map<CannonMount.Id, Claim> CLAIMS = new HashMap<>();
    private static boolean registered;

    /** From PlundererCannonsFeature.init (mod constructor). Idempotent. */
    public static synchronized void init() {
        if (registered) return;
        registered = true;
        MinecraftForge.EVENT_BUS.addListener(CannonClaimManager::onLevelTick);
        MinecraftForge.EVENT_BUS.addListener(CannonClaimManager::onChunkUnload);
        MinecraftForge.EVENT_BUS.addListener(CannonClaimManager::onEntityLeave);
        MinecraftForge.EVENT_BUS.addListener(CannonClaimManager::onLivingDeath);
        MinecraftForge.EVENT_BUS.addListener(CannonClaimManager::onLevelUnload);
        MinecraftForge.EVENT_BUS.addListener(CannonClaimManager::onServerStopped);
    }

    /** Unclaimed, expired, or already held by {@code holder}. */
    public static boolean isAvailableTo(CannonMount.Id id, Entity holder) {
        Claim c = CLAIMS.get(id);
        return c == null || c.holder().equals(holder.getUUID()) || c.expiresAt() <= holder.level().getGameTime();
    }

    /** Claims or renews the lease; returns false (no change) while another holder's lease is still live. */
    public static boolean tryClaim(CannonMount.Id id, Entity holder) {
        if (holder.level().isClientSide() || !isAvailableTo(id, holder)) return false;
        CLAIMS.put(id, new Claim(holder.getUUID(), holder.level().getGameTime() + LEASE_TICKS));
        return true;
    }

    public static void release(CannonMount.Id id, Entity holder) {
        Claim c = CLAIMS.get(id);
        if (c != null && c.holder().equals(holder.getUUID())) CLAIMS.remove(id);
    }

    public static void releaseAll(UUID holder) {
        CLAIMS.values().removeIf(c -> c.holder().equals(holder));
    }

    private static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.level.isClientSide() || CLAIMS.isEmpty()) return;
        long now = event.level.getGameTime();
        if (now % PURGE_INTERVAL != 0) return;
        ResourceKey<Level> dim = event.level.dimension();
        CLAIMS.entrySet().removeIf(en -> en.getKey().dimension().equals(dim) && en.getValue().expiresAt() <= now);
    }

    private static void onChunkUnload(ChunkEvent.Unload event) {
        if (CLAIMS.isEmpty() || !(event.getLevel() instanceof ServerLevel level)) return;
        ChunkPos cp = event.getChunk().getPos();
        ResourceKey<Level> dim = level.dimension();
        CLAIMS.keySet().removeIf(id -> id.pos() != null && id.dimension().equals(dim) && new ChunkPos(id.pos()).equals(cp));
    }

    /** Death removal, despawn, unload, dimension change: releases every lease the entity held. */
    private static void onEntityLeave(EntityLeaveLevelEvent event) {
        if (CLAIMS.isEmpty() || event.getLevel().isClientSide()) return;
        UUID u = event.getEntity().getUUID();
        releaseAll(u);
        CLAIMS.keySet().removeIf(id -> u.equals(id.entity()));   // entity mounts (B1 boats) that leave
    }

    /**
     * Immediate release on death: {@code LivingEntity.isImmobile()} is true while dying, so {@code serverAiStep}
     * stops running and the goal never gets {@code stop()}; {@link EntityLeaveLevelEvent} only arrives with the
     * removal, about 20 ticks later.
     */
    private static void onLivingDeath(LivingDeathEvent event) {
        if (!CLAIMS.isEmpty() && !event.getEntity().level().isClientSide()) releaseAll(event.getEntity().getUUID());
    }

    private static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            ResourceKey<Level> dim = level.dimension();
            CLAIMS.keySet().removeIf(id -> id.dimension().equals(dim));
        }
    }

    private static void onServerStopped(ServerStoppedEvent event) {
        CLAIMS.clear();   // singleplayer world switch
    }
}
