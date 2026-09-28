// A2c: mirrors Supplementaries 3.9.9 CannonBlockTile's non-player shootProjectile ownership path.
package com.temog.contraband.mixin.supplementaries;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.temog.contraband.content.plunderer.PlundererCannonsFeature;
import com.temog.contraband.core.cannon.CannonFireService;
import com.temog.contraband.core.cannon.MobCannonSupply;
import com.temog.contraband.core.cannon.PendingShooter;
import net.mehvahdjukaar.supplementaries.common.block.fire_behaviors.IFireItemBehavior;
import net.mehvahdjukaar.supplementaries.common.block.tiles.CannonBlockTile;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.UUID;

@Mixin(CannonBlockTile.class)   // members carry their own remap: Supplementaries-only ones false, vanilla overrides default
public abstract class CannonBlockTileMixin {

    @Shadow(remap = false)
    @Nullable
    private UUID playerWhoIgnitedUUID;

    /**
     * S3-3: provenance for the pending shot ("was the igniter a non-player entity"), recorded when ignition is
     * accepted rather than resolved lazily from {@link #playerWhoIgnitedUUID} at fire time - the igniter entity
     * can die/unload during the fuse (a player killing the gunner is the usual case), and by fire time
     * {@code level.getEntity(playerWhoIgnitedUUID)} then returns null with no way to tell "no igniter" apart
     * from "a mob igniter that is now gone". Kept in sync with {@link #playerWhoIgnitedUUID} (both are set from
     * the same {@code entityWhoIgnited} parameter, only at an accepted ignition) and persisted alongside it so a
     * chunk save/reload during the fuse does not lose it.
     */
    @Unique
    private boolean contraband$mobIgnited;

    /**
     * C3 (Astra consult): true for the fuse currently burning (or about to fire with a zero fuse time) iff its
     * igniter is a fuel-ignoring shooter (Plunderer). Read and cleared by {@link #contraband$topUpMobFuelPost}
     * regardless of outcome - one ignite/fire cycle, one allowance. Persisted alongside
     * {@link #contraband$mobIgnited} (same reasoning: a chunk save/reload during the fuse must not lose it, or a
     * plunderer-ignited fuse would silently fail to ever fire after reload for lack of real fuel).
     */
    @Unique
    private boolean contraband$fuelIgnoringIgnite;

    /**
     * C3 (Astra consult): while a fuel top-up is in effect for the current {@code fire()} call, the real amount
     * that was in the slot before the top-up (0 when it was empty); {@code -1} when no top-up is pending. Never
     * persisted - set at the HEAD of {@code fire()} and always consumed/cleared at its TAIL, so it never spans a
     * tick boundary a save could land on.
     */
    @Unique
    private int contraband$mobFuelPreCount = -1;

    @Shadow(remap = false) public abstract byte getPowerLevel();
    @Shadow(remap = false) public abstract ItemStack getFuel();
    @Shadow(remap = false) public abstract void setFuel(ItemStack stack);

    // TAIL is the accepted-ignition point here: CannonBlockTile.ignite(Entity) (1.20.1-3.1.43 and 1.21.1-3.9.9
    // alike) returns early (fuseTimer > 0, or the projectile slot is empty) before doing anything else, and never
    // fires synchronously from within ignite() itself - firing only ever happens later from tick()'s fuseTimer
    // countdown. So TAIL only runs on the path that actually accepted the ignition, before any shot is fired.
    @Inject(method = "ignite(Lnet/minecraft/world/entity/Entity;)V", at = @At("TAIL"), remap = false, require = 1)
    private void contraband$recordIgniter(@Nullable Entity entityWhoIgnited, CallbackInfo ci) {
        this.contraband$mobIgnited = entityWhoIgnited != null && !(entityWhoIgnited instanceof Player);
        this.contraband$fuelIgnoringIgnite = entityWhoIgnited instanceof LivingEntity living
                && MobCannonSupply.mobIgnoresFuel(living);
    }

    // saveAdditional/load override vanilla BlockEntity methods (SRG-named in the production Supplementaries jar), so
    // these two injectors stay remapped (CONVENTIONS s8 remap rules); the others target Supplementaries-only members.
    @Inject(method = "saveAdditional(Lnet/minecraft/nbt/CompoundTag;)V", at = @At("TAIL"), require = 1)
    private void contraband$saveMobIgnited(CompoundTag tag, CallbackInfo ci) {
        tag.putBoolean("contraband_mob_ignited", this.contraband$mobIgnited);
        tag.putBoolean("contraband_fuel_ignoring_ignite", this.contraband$fuelIgnoringIgnite);
    }

    @Inject(method = "load(Lnet/minecraft/nbt/CompoundTag;)V", at = @At("TAIL"), require = 1)
    private void contraband$loadMobIgnited(CompoundTag tag, CallbackInfo ci) {
        this.contraband$mobIgnited = tag.getBoolean("contraband_mob_ignited");
        this.contraband$fuelIgnoringIgnite = tag.getBoolean("contraband_fuel_ignoring_ignite");
    }

    /**
     * C3 (Astra consult): the previous fix topped the tile's ordinary, hopper-extractable fuel slot up at ignition
     * time and left it there for the whole fuse - a renewable gunpowder source (pull it back out mid-fuse via
     * hopper, the shot then fails for lack of fuel at fuse completion, and the next ignite attempt just generates
     * more without ever consuming a projectile). {@code fire()} runs synchronously from the fuseTimer countdown in
     * {@code tick()}: top the real fuel up to exactly {@code getPowerLevel()} right here, at HEAD, only when it is
     * short and only for a fuel-ignoring ignite, so the allowance exists only for the duration of this one call.
     */
    @Inject(method = "fire()V", at = @At("HEAD"), remap = false, require = 1)
    private void contraband$topUpMobFuelPre(CallbackInfo ci) {
        if (!this.contraband$fuelIgnoringIgnite) return;

        int needed = this.getPowerLevel();
        ItemStack fuel = this.getFuel();
        if (fuel.isEmpty() || fuel.getCount() < needed) {
            this.contraband$mobFuelPreCount = fuel.isEmpty() ? 0 : fuel.getCount();
            this.setFuel(new ItemStack(Items.GUNPOWDER, needed));
        }
    }

    /**
     * Companion to {@link #contraband$topUpMobFuelPre}: if the shot did not actually consume the topped-up fuel
     * (ammo rejected by the mob allowlist, the projectile stack emptied out from under it, or the fired
     * {@code IFireItemBehavior} itself failed), the slot still holds the full topped-up amount - roll it back to
     * the real pre-top-up amount so nothing extra is ever left sitting in the slot for a player or hopper to loot.
     * A successful shot already shrank the slot below {@code needed} (down to what the real+allowance total minus
     * {@code powerLevel} leaves, which the top-up always sizes to exactly 0), so no action is needed there.
     */
    // RETURN, not TAIL: fire() returns early when !hasFuelAndProjectiles() (3.1.43 CannonBlockTile.java:376), and TAIL
    // only matches the final return, which would leave the topped-up gunpowder in the slot.
    @Inject(method = "fire()V", at = @At("RETURN"), remap = false, require = 1)
    private void contraband$topUpMobFuelPost(CallbackInfo ci) {
        this.contraband$fuelIgnoringIgnite = false;   // one allowance per ignite/fire cycle, spent either way

        if (this.contraband$mobFuelPreCount < 0) return;
        int preCount = this.contraband$mobFuelPreCount;
        this.contraband$mobFuelPreCount = -1;

        int needed = this.getPowerLevel();
        ItemStack fuel = this.getFuel();
        if (!fuel.isEmpty() && fuel.getCount() >= needed) {
            this.setFuel(preCount > 0 ? new ItemStack(Items.GUNPOWDER, preCount) : ItemStack.EMPTY);
        }
    }

    @WrapOperation(
            method = "shootProjectile(Lnet/minecraft/server/level/ServerLevel;)Z",
            remap = false,
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/mehvahdjukaar/supplementaries/common/block/fire_behaviors/IFireItemBehavior;fire(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;FLnet/minecraft/world/phys/Vec3;FILnet/minecraft/world/entity/player/Player;)Z",
                    remap = false
            )
    )
    private boolean contraband$fireAsMob(
            IFireItemBehavior behavior,
            ItemStack stack,
            ServerLevel level,
            BlockPos pos,
            float fireOffset,
            Vec3 direction,
            float power,
            int inaccuracy,
            @Nullable Player owner,
            Operation<Boolean> original
    ) {
        // owner != null: the shot is already attributed to an online player (controllingPlayer, or
        // playerWhoIgnitedUUID resolving to one) - fall through to the normal path regardless of provenance.
        if (owner != null || !this.contraband$mobIgnited || !PlundererCannonsFeature.isActive()) {
            return original.call(behavior, stack, level, pos, fireOffset, direction, power, inaccuracy, owner);
        }

        // Mob-origin shot. Resolve the actual igniter if it is still around, but classification (contraband$mobIgnited),
        // ammo permission and Q-MG all apply even when it is not - a dead/unloaded igniter is not "no igniter".
        Entity resolvedShooter = this.playerWhoIgnitedUUID != null ? level.getEntity(this.playerWhoIgnitedUUID) : null;
        if (resolvedShooter instanceof Player) {
            // playerWhoIgnitedUUID was reassigned to a player since ignite() recorded the mob provenance flag
            // (e.g. a player re-ignited an already-fused cannon's tile some other way); treat as the normal path.
            return original.call(behavior, stack, level, pos, fireOffset, direction, power, inaccuracy, owner);
        }

        boolean ammoAllowed = resolvedShooter != null
                ? CannonFireService.isAmmoAllowedFor(resolvedShooter, stack)
                : CannonFireService.isMobAmmoAllowed(stack);
        if (!ammoAllowed) {
            this.contraband$mobIgnited = false;
            return false;   // explicitly reject disallowed mob ammunition rather than falling through unrestricted
        }

        CannonFireService.applyMobGriefingRule(level, stack, resolvedShooter);

        boolean shot = resolvedShooter != null
                ? PendingShooter.callAs(resolvedShooter, level,
                        () -> original.call(behavior, stack, level, pos, fireOffset, direction, power, inaccuracy, null))
                : original.call(behavior, stack, level, pos, fireOffset, direction, power, inaccuracy, null);
        this.contraband$mobIgnited = false;   // firing attempt (successful or not) is complete
        return shot;
    }
}

