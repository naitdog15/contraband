// B3: owner widening without changing IFireItemBehavior (lot1-pirates.md A2 item 3; CONVENTIONS s11 row 2)
package com.temog.contraband.core.cannon;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import org.jetbrains.annotations.Nullable;

import java.util.function.BooleanSupplier;

public final class PendingShooter {
    private PendingShooter() {}

    private record Pending(Entity shooter, ServerLevel level) {}

    private static final ThreadLocal<Pending> CURRENT = new ThreadLocal<>();
    private static boolean registered;

    /** Called once from CannonFireFeature.init (mod constructor). Idempotent. */
    public static synchronized void init() {
        if (registered) return;
        registered = true;
        MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST, PendingShooter::onEntityJoin);
    }

    /**
     * Runs {@code action} with {@code shooter} as the pending owner for projectiles that join {@code level} during
     * the call with no owner. Nesting-safe: the previous pending shooter is restored when the action finishes.
     */
    public static boolean callAs(Entity shooter, ServerLevel level, BooleanSupplier action) {
        Pending outer = CURRENT.get();
        CURRENT.set(new Pending(shooter, level));
        try {
            return action.getAsBoolean();
        } finally {
            if (outer == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(outer);
            }
        }
    }

    /** Returns the pending shooter for {@code level} on this thread, or {@code null}. */
    @Nullable
    public static Entity current(Level level) {
        Pending pending = CURRENT.get();
        return pending != null && pending.level() == level ? pending.shooter() : null;
    }

    private static void onEntityJoin(EntityJoinLevelEvent event) {
        Pending pending = CURRENT.get();
        if (pending == null || event.loadedFromDisk() || event.getLevel() != pending.level()) return;

        if (event.getEntity() instanceof Projectile projectile
                && projectile != pending.shooter()
                && projectile.getOwner() == null) {
            projectile.setOwner(pending.shooter());
        }
    }
}

