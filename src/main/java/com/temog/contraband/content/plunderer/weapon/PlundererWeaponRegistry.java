package com.temog.contraband.content.plunderer.weapon;

import com.temog.contraband.registry.ContrabandRegistries;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.RegistryObject;

/**
 * Plunderer weapons: the Captain's cutlass and the Gunner's flintlock rifle (both also usable by players).
 * Everything is server-authoritative; sounds and particles are vanilla. Static helpers shared with the mob goals:
 * <pre>
 * CutlassCombat.canUseAbilities(Player): boolean            cheap side-independent ability gate (players)
 * CutlassCombat.isBehind(LivingEntity attacker, LivingEntity target): boolean   within 50 deg of straight behind, dist &lt;= 4.5
 * CutlassCombat.strike(LivingEntity attacker, LivingEntity target, float damage, boolean resetIframes): boolean
 *     melee hit with 0.3 knockback and sweep particle; mobAttack source for mobs, playerAttack for players
 * ShadowStep.findStand(Level, LivingEntity user, double x, double yHint, double z): Vec3 or null   floor-snapped safe feet position
 * ShadowStep.isSafeStand(Level, Vec3 feetPos, LivingEntity user): boolean
 * ShadowStep.findLanding(Level, LivingEntity user, Vec3 dir, double maxDist): Vec3 or null       blink target along a horizontal dir
 * ShadowStep.blink(ServerLevel, LivingEntity user, Vec3 dest, boolean invisible): void          teleport + particles + sound
 * RifleBallistics.fire(ServerLevel, LivingEntity shooter, Vec3 origin, Vec3 aimPoint, float damage, double range, boolean playerSource): Entity
 *     hitscan (origin = shooter eye); returns the entity hit or null
 * RifleBallistics.shoot(...same args...): ShotResult(Entity hit, Vec3 end)   like fire but also reports the real ray end
 * RifleBallistics.fireAndTrace(...same args...): ShotResult   shoot + muzzle + tracer in one call (what the player item uses)
 * RifleBallistics.muzzle(ServerLevel, LivingEntity, Vec3 origin, Vec3 dir): void   flash, smoke and shot sound
 * RifleBallistics.tracer(ServerLevel, Vec3 from, Vec3 to): void                    capped particle line
 * RifleBallistics.aimLine(ServerLevel, Vec3 from, Vec3 to): void                   thin red telegraph laser (capped)
 * RifleBallistics.muzzlePos(LivingEntity, Vec3 dir): Vec3                          visual muzzle point
 * </pre>
 */
public final class PlundererWeaponRegistry {
    private PlundererWeaponRegistry() {}

    public static final RegistryObject<Item> CUTLASS = ContrabandRegistries.ITEMS.register("plunderer_cutlass",
            () -> new PlundererCutlassItem(new Item.Properties()));

    public static final RegistryObject<Item> FLINTLOCK_RIFLE = ContrabandRegistries.ITEMS.register("flintlock_rifle",
            () -> new FlintlockRifleItem(new Item.Properties().stacksTo(1).durability(250)));

    /** Forces class-loading from PlundererWeaponFeature.init, before RegisterEvent. */
    static void init() {}
}
