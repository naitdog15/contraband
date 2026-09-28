// Lane 1 (cannon-restock, docs/impl/cannon-restock/LEAD-PLAN.md "API contract"): shared cannon-supply helpers for
// mob-operated mounts. Frozen API: both cannon-restock lanes code against these four static methods.
package com.temog.contraband.core.cannon;

import com.temog.contraband.content.cannonboat.CannonBoatEntity;
import com.temog.contraband.content.plunderer.PlundererEntity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

public final class MobCannonSupply {
    private MobCannonSupply() {}

    /** True when {@code mount} has a projectile loaded, independent of fuel. */
    public static boolean hasProjectile(CannonMount mount) {
        return !mount.projectile().isEmpty();
    }

    /** Owner ruling (LEAD-PLAN decision 1, Q-RS): Plunderers carry unlimited gunpowder. */
    public static boolean mobIgnoresFuel(LivingEntity shooter) {
        return shooter instanceof PlundererEntity;
    }

    // C3 (Astra consult): the previous topUpFuelForShot() wrote the plunderer's fuel allowance straight into the
    // mount's ordinary, hopper-extractable fuel slot at ignition time and left it there for the whole fuse - a
    // renewable gunpowder source (pull it back out via hopper, the shot then fails for lack of fuel, and the next
    // ignite attempt just generates more without ever consuming a projectile), and it ran before canBeFiredBy()/
    // fire() could reject the attempt at all. Both mount implementations (BlockCannonAdapter via
    // CannonBlockTileMixin, CannonBoatEntity directly) now top their real fuel slot up to exactly what that shot
    // needs only inside the single synchronous call that actually consumes it (fuse completion), and roll the
    // top-up back out immediately if that call did not consume it - so the allowance is never observable through
    // inventory slots or block/entity drops. CannonMount.canBeFiredBy() and each mount's fire()/ignite() grant
    // ignition itself (no cooldown/fuse, an allowed projectile) via mobIgnoresFuel() directly, without needing a
    // real fuel stack to already be present.

    /**
     * Merges {@code stack} into a cannon's projectile slot (a placed cannon's slot 1, or a {@link CannonBoatEntity}'s
     * container slot 1); returns the leftover (EMPTY on a full insert). Boat restock (LEAD-PLAN-r3.md D4): both
     * mounts respect their own {@code canPlaceItem}/max-stack-size before merging. Any other {@code CannonMount}, or
     * a mount whose slot rejects the item, returns {@code stack} unchanged.
     */
    public static ItemStack insertProjectile(CannonMount mount, ItemStack stack) {
        if (mount instanceof BlockCannonAdapter adapter) return adapter.insertProjectile(stack);
        if (mount instanceof CannonBoatEntity boat) return boat.insertProjectile(stack);
        return stack;
    }
}
