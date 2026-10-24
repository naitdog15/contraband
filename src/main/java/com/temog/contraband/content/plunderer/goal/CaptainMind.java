// New (plunderer v3, lord lane). The Plunderlord's coward brain: decides passive versus engaged. He keeps to his quarters and
// leaves the fighting to the crew until he is provoked (hurt, trespass, cornered) or the crew aboard is nearly gone.
// Server side, main thread only. PlundererEntity.tickCaptain calls tick() every tick and hurt() calls onHurt().
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.Contraband;
import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.content.plunderer.PlundererVariant;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

public final class CaptainMind {
    private CaptainMind() {}

    public static final int REASON_PROVOKED = 1, REASON_TRESPASS = 2, REASON_CORNERED = 3, REASON_LAST_STAND = 4;
    static final double CORNER_DIST = 3.0D;
    static final int CORNER_TICKS = 30;
    static final int STALE_DIST = 48, NEAR_SHIP_INFLATE = 8, OFF_SHIP_DISENGAGE = 200, ENGAGE_FAILSAFE = 300;
    private static final int POLL = 10;

    // {cornerTicks, offShipTicks}; weak so a removed lord is collected.
    private static final Map<PlundererEntity, int[]> STATE = new WeakHashMap<>();

    /** An entity he would fight: alive, same level, attackable, not crew or a fellow raider. */
    public static boolean isThreat(PlundererEntity c, @Nullable LivingEntity t) {
        return t != null && t.isAlive() && t.level() == c.level() && c.canAttack(t)
                && !CombatRangePolicy.isAllied(c, t) && !(t instanceof PlundererEntity);
    }

    /** A threat of the kinds that count as trespassing in the quarters (players that are not creative or spectator, iron golems). */
    public static boolean isIntruder(PlundererEntity c, LivingEntity t) {
        return isThreat(c, t) && AlarmIntruderTargetGoal.isIntruderType(t);
    }

    /** The galleon box inflated by {@link #NEAR_SHIP_INFLATE} contains the entity. */
    public static boolean nearShip(StructureStart ship, Entity e) {
        return ship.getBoundingBox().inflatedBy(NEAR_SHIP_INFLATE).isInside(e.blockPosition());
    }

    private static List<PlundererEntity> crew(ServerLevel sl, PlundererEntity c, StructureStart ship) {
        var box = ship.getBoundingBox().inflatedBy(4);
        return sl.getEntitiesOfClass(PlundererEntity.class, AABB.of(box),
                e -> e != c && e.isAlive() && !e.isDecoy() && e.getVariant() != PlundererVariant.CAPTAIN
                        && (e.getShipHomePos() == null || box.isInside(e.getShipHomePos())));
    }

    /** Living crew on the ship's footprint, not counting him, any other lord or any mirage decoy. */
    public static int countCrew(ServerLevel sl, PlundererEntity c, StructureStart ship) {
        return crew(sl, c, ship).size();
    }

    /** The nearest threat any crewman aboard is fighting, so a lord shut in his cabin learns of it. */
    @Nullable
    static LivingEntity crewReportedThreat(ServerLevel sl, PlundererEntity c, StructureStart ship) {
        LivingEntity best = null;
        double bestSq = Double.MAX_VALUE;
        for (PlundererEntity e : crew(sl, c, ship)) {
            LivingEntity t = e.getTarget();
            if (!isThreat(c, t) || !nearShip(ship, t)) continue;
            double d = c.distanceToSqr(t);
            if (d < bestSq) {
                bestSq = d;
                best = t;
            }
        }
        return best;
    }

    public static void tick(ServerLevel sl, PlundererEntity c) {
        if (c.isDecoy() || (c.tickCount + c.getId()) % POLL != 0) return;
        int[] st = STATE.computeIfAbsent(c, k -> new int[2]);
        long now = sl.getGameTime();
        boolean every20 = ((c.tickCount + c.getId()) / POLL) % 2 == 0;
        StructureStart ship = c.getBoardingShip();

        // Stale target: targets set from outside (crew report, alertOthers) are never cleared by a running target goal.
        LivingEntity t = c.getTarget();
        if (t != null && (!t.isAlive() || t.level() != c.level()
                || (c.distanceToSqr(t) > (double) STALE_DIST * STALE_DIST && (ship == null || !nearShip(ship, t))))) {
            c.setTarget(null);
            t = null;
        }

        // Home migration, every captain: a v2 deck lord or an old worldgen captain moves his home into the quarters.
        CaptainQuarters.Layout l = ship == null ? null : CaptainQuarters.of(sl, ship, c);
        if (l != null && (c.tickCount + c.getId()) % 100 == 0) {
            var home = c.getShipHomePos();
            if (home == null || !l.contains(home)) c.setShipHome(l.anchor());
        }

        if (!ContrabandConfig.Plunderer.CAPTAIN_MINIBOSS.get()) {
            if (c.isCaptainEngaged()) c.disengageCaptain();
            return;
        }

        if (!c.isCaptainEngaged()) {
            st[1] = 0;
            if (every20 && t == null && ship != null) {
                LivingEntity reported = crewReportedThreat(sl, c, ship);
                if (reported != null) {
                    c.setTarget(reported);
                    t = reported;
                }
            }
            // Trespass first, target or not: a player can step into the quarters before any target goal has picked him up.
            if (l != null) {
                LivingEntity in = CaptainQuarters.nearestIntruderInside(sl, c, l);
                if (in != null) {
                    engage(c, in, REASON_TRESPASS);
                    return;
                }
            }
            if (!isThreat(c, t)) {
                st[0] = 0;
                return;
            }
            if (c.distanceToSqr(t) <= CORNER_DIST * CORNER_DIST && c.hasLineOfSight(t)) st[0] += POLL;
            else st[0] = 0;
            if (st[0] >= CORNER_TICKS) {
                engage(c, t, REASON_CORNERED);
                return;
            }
            if (every20 && ship != null && nearShip(ship, t)
                    && countCrew(sl, c, ship) <= ContrabandConfig.Plunderer.CAPTAIN_LAST_STAND_CREW.get()) {
                engage(c, t, REASON_LAST_STAND);
            }
            return;
        }

        st[0] = 0;
        if (ship != null && (t == null || !nearShip(ship, t))) st[1] += POLL;
        else st[1] = 0;
        if (st[1] >= OFF_SHIP_DISENGAGE) {
            st[1] = 0;
            c.disengageCaptain();
            return;
        }
        // A lure that could never start must not keep him holding back for good.
        if (!c.isStandOffDone() && now - c.getEngagedAt() >= ENGAGE_FAILSAFE) c.markStandOffDone();
    }

    private static void engage(PlundererEntity c, LivingEntity target, int reason) {
        c.engageCaptain(target, reason);
        Contraband.LOGGER.debug("Plunderlord {} engages {} (reason {})", c.getId(), target.getName().getString(), reason);
    }

    /** Hit by an enemy: he fights. Falls, drowning and other environmental damage never provoke. */
    public static void onHurt(PlundererEntity c, DamageSource source) {
        if (c.isDecoy() || !ContrabandConfig.Plunderer.CAPTAIN_MINIBOSS.get()) return;
        if (source.getEntity() instanceof LivingEntity a && a != c && isThreat(c, a)) c.engageCaptain(a, REASON_PROVOKED);
    }
}
