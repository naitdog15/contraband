package com.temog.contraband.content.plunderer.weapon;

import com.temog.contraband.Contraband;
import com.temog.contraband.registry.ContrabandRegistries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraftforge.registries.RegistryObject;

/**
 * Plunderer weapons: the Captain's cutlass and the Gunner's flintlock rifle (both also usable by players).
 * Everything is server-authoritative; the cutlass backstab sound is registered below, and the rifle's sounds and particles live in RifleRegistry. Static helpers shared with the mob goals:
 * <pre>
 * CutlassCombat.canUseAbilities(Player): boolean            cheap side-independent ability gate (players)
 * CutlassCombat.isBackstab(LivingEntity attacker, LivingEntity target): boolean   body cone 50 deg + outside head view, reach 4.5 to edge
 * CutlassCombat.isBehindPosition(LivingEntity target, double x, double z): boolean   cone only, no reach (AI landing checks)
 * CutlassCombat.backDirection(LivingEntity target): Vec3   unit vector out of the target's back
 * CutlassCombat.BACKSTAB_MULTIPLIER (2.0) / BACKSTAB_LOCKOUT_TICKS (10)   applied only in CutlassEvents; never multiply again
 * CutlassCombat.strike(LivingEntity attacker, LivingEntity target, float damage, boolean resetIframes): boolean
 *     melee hit with 0.3 knockback and sweep particle; mobAttack source for mobs, playerAttack for players
 * ShadowStep.findStand(Level, LivingEntity user, double x, double yHint, double z): Vec3 or null   floor-snapped safe feet position
 * ShadowStep.isSafeStand(Level, Vec3 feetPos, LivingEntity user): boolean
 * ShadowStep.findLanding(Level, LivingEntity user, Vec3 dir, double maxDist): Vec3 or null       blink target along a horizontal dir
 * ShadowStep.blink(ServerLevel, LivingEntity user, Vec3 dest, boolean invisible): void          teleport + particles + sound
 * ShadowStep.blink(ServerLevel, LivingEntity user, Vec3 dest, boolean invisible, boolean bursts): void   bursts=false = silent Mirage relocation (lord)
 * RifleBallistics.fire(ServerLevel, LivingEntity shooter, Vec3 origin, Vec3 aimPoint, float damage, double range, boolean playerSource): Entity
 *     hitscan (origin = shooter eye); returns the entity hit or null
 * RifleBallistics.shoot(...same args...): ShotResult(Entity hit, Vec3 end)   like fire but also reports the real ray end
 * RifleBallistics.fireAndTrace(...same args...): ShotResult   shoot + muzzle + block-hit flecks in one call (player item and Gunner)
 * RifleBallistics.muzzle(ServerLevel, LivingEntity, Vec3 origin, Vec3 dir): void   flash, smoke and shot sound
 * RifleBallistics.cue(Level, LivingEntity source, Cue): void   non-shot rifle sounds (load, cock, lock, dry fire); server only
 * RifleBallistics.dropBall(ServerLevel, LivingEntity shooter, ItemStack ball): void   choked ball spilled at the lock (Gunner)
 * RifleBallistics.muzzlePos(LivingEntity, Vec3 dir): Vec3                          visual muzzle point
 * </pre>
 */
public final class PlundererWeaponRegistry {
    private PlundererWeaponRegistry() {}

    public static final RegistryObject<Item> CUTLASS = ContrabandRegistries.ITEMS.register("plunderer_cutlass",
            () -> new PlundererCutlassItem(new Item.Properties()));

    public static final RegistryObject<Item> FLINTLOCK_RIFLE = ContrabandRegistries.ITEMS.register("flintlock_rifle",
            () -> new FlintlockRifleItem(new Item.Properties().stacksTo(1).durability(250)));

    public static final RegistryObject<RecipeSerializer<CutlassSmeltingRecipes.Smelting>> CUTLASS_SMELTING =
            ContrabandRegistries.RECIPE_SERIALIZERS.register("cutlass_smelting", CutlassSmeltingRecipes.SmeltingSerializer::new);
    public static final RegistryObject<RecipeSerializer<CutlassSmeltingRecipes.Blasting>> CUTLASS_BLASTING =
            ContrabandRegistries.RECIPE_SERIALIZERS.register("cutlass_blasting", CutlassSmeltingRecipes.BlastingSerializer::new);

    /** Cutlass backstab hit (CutlassEvents). Sound files: assets/contraband/sounds/item/plunderer_cutlass/backstab1-3.ogg. */
    public static final RegistryObject<SoundEvent> CUTLASS_BACKSTAB = ContrabandRegistries.SOUND_EVENTS.register(
            "item.plunderer_cutlass.backstab", () -> SoundEvent.createVariableRangeEvent(Contraband.id("item.plunderer_cutlass.backstab")));

    /** Forces class-loading from PlundererWeaponFeature.init, before RegisterEvent. */
    static void init() {}
}
