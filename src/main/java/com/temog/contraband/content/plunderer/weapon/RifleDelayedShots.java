package com.temog.contraband.content.plunderer.weapon;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;

/**
 * Slow-ball shots (copper and other nuggets): still hitscan, but resolved a few ticks after the trigger. The ray is
 * fixed when the shot goes off and the delay is the travel time to whatever it was aimed at, so a target that moves
 * off the line in the meantime is missed. Resolved shots use the same hit rules as the instant shot. A shot is lost
 * if its shooter is gone or the level unloads.
 */
public final class RifleDelayedShots {
    private record Pending(UUID shooter, Vec3 origin, Vec3 dir, float damage, double range, long tick) {}

    private static final Map<ResourceKey<Level>, List<Pending>> QUEUE = new HashMap<>();

    private RifleDelayedShots() {}

    public static void schedule(ServerLevel level, LivingEntity shooter, Vec3 origin, Vec3 dir, float damage, double range, int delayTicks) {
        QUEUE.computeIfAbsent(level.dimension(), k -> new ArrayList<>())
                .add(new Pending(shooter.getUUID(), origin, dir.normalize(), damage, range, level.getGameTime() + delayTicks));
    }

    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;
        List<Pending> list = QUEUE.get(level.dimension());
        if (list == null || list.isEmpty()) return;
        long now = level.getGameTime();
        List<Pending> due = new ArrayList<>();
        for (Iterator<Pending> it = list.iterator(); it.hasNext();) {   // detach first: a hit can run arbitrary death listeners
            Pending p = it.next();
            if (p.tick() <= now) {
                due.add(p);
                it.remove();
            }
        }
        for (Pending p : due) {
            if (!(level.getEntity(p.shooter()) instanceof LivingEntity shooter) || !shooter.isAlive()) continue;
            RifleBallistics.ShotResult r = RifleBallistics.shoot(level, shooter, p.origin(), p.origin().add(p.dir()), p.damage(), p.range(), true);
            if (r.hit() == null) RifleBallistics.blockImpact(level, shooter, r.end(), p.dir());
        }
    }

    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) QUEUE.remove(level.dimension());
    }
}
