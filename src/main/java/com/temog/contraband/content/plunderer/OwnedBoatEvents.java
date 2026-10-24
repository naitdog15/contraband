package com.temog.contraband.content.plunderer;

import net.minecraft.world.entity.Entity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.nbt.CompoundTag;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraft.world.phys.EntityHitResult;

import java.util.ArrayList;

public final class OwnedBoatEvents {
    public static final String OWNER_TAG = "contraband_owner";

    private OwnedBoatEvents() {}

    public static boolean isOwnedBoat(Entity entity) {
        return entity instanceof Boat && entity.getPersistentData().hasUUID(OWNER_TAG);
    }

    // Pending outcomes survive a save while the owner is unloaded; consumed when it next ticks.
    private static final ResourceLocation BOAT_STATES = new ResourceLocation("contraband", "owned_boats");

    private static PlundererEntity owner(Entity boat) {
        if (!isOwnedBoat(boat) || !(boat.level() instanceof ServerLevel level)) return null;
        Entity owner = level.getEntity(boat.getPersistentData().getUUID(OWNER_TAG));
        return owner instanceof PlundererEntity p ? p : null;
    }

    private static boolean isProtected(Entity boat) {
        PlundererEntity owner = owner(boat);
        return owner != null && owner.isAlive();
    }

    private static void recordState(Boat boat, PlundererEntity.ReserveBoatState state) {
        if (!(boat.level() instanceof ServerLevel level) || !isOwnedBoat(boat)) return;
        CompoundTag states = level.getServer().getCommandStorage().get(BOAT_STATES).copy();
        states.putString(boat.getUUID().toString(), state.name());
        level.getServer().getCommandStorage().set(BOAT_STATES, states);
    }

    public static String takeState(ServerLevel level, java.util.UUID boat) {
        CompoundTag states = level.getServer().getCommandStorage().get(BOAT_STATES).copy();
        String state = states.getString(boat.toString());
        if (!state.isEmpty()) {
            states.remove(boat.toString());
            level.getServer().getCommandStorage().set(BOAT_STATES, states);
        }
        return state;
    }

    public static void stow(Boat boat) {
        if (!isOwnedBoat(boat) || !boat.isAlive() || !boat.getPassengers().isEmpty()) return;
        PlundererEntity owner = owner(boat);
        if (owner != null) owner.acceptOwnedBoatState(boat.getUUID(), PlundererEntity.ReserveBoatState.STOWED);
        else recordState(boat, PlundererEntity.ReserveBoatState.STOWED);
        boat.getPersistentData().remove(OWNER_TAG);
        boat.discard();
    }

    public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
        Entity entity = event.getEntity();
        if (!event.getLevel().isClientSide && entity instanceof Boat boat && isOwnedBoat(boat)
                && (boat.getRemovalReason() == Entity.RemovalReason.KILLED
                    || boat.getRemovalReason() == Entity.RemovalReason.DISCARDED)) {
            PlundererEntity owner = owner(boat);
            if (owner != null) owner.acceptOwnedBoatState(boat.getUUID(), PlundererEntity.ReserveBoatState.SPENT);
            else recordState(boat, PlundererEntity.ReserveBoatState.SPENT);
        }
    }

    public static void onAttackEntity(AttackEntityEvent event) {
        if (isProtected(event.getTarget())) event.setCanceled(true);
    }

    public static void onProjectileImpact(ProjectileImpactEvent event) {
        if (event.getProjectile().getOwner() instanceof Player
                && event.getRayTraceResult() instanceof EntityHitResult hit && isProtected(hit.getEntity())) {
            event.setImpactResult(ProjectileImpactEvent.ImpactResult.STOP_AT_CURRENT_NO_DAMAGE);
        }
    }

    public static void onExplosionDetonate(ExplosionEvent.Detonate event) {
        if (event.getExplosion().getIndirectSourceEntity() instanceof Player) {
            event.getAffectedEntities().removeIf(OwnedBoatEvents::isProtected);
        }
    }

    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        // Forge captures every spawnAtLocation drop, including fall breakage, without changing global drops.
        if (!event.getLevel().isClientSide && isOwnedBoat(event.getEntity())) {
            event.getEntity().captureDrops(new ArrayList<>());
        }
    }
}
