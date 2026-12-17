package com.temog.contraband.compat;

import com.temog.contraband.Contraband;
import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.content.plunderer.goal.HomeAwareRandomStrollGoal;
import com.temog.notminelegacy.concord.social.ChatMoment;
import com.temog.notminelegacy.concord.social.ConcordSocial;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;

/**
 * Soft-dependency bridge to the nml_concord chat framework. The ONLY class that imports Concord; it is
 * touched solely from {@link #init()}, which the caller guards with {@code ModList.isLoaded("nml_concord")}.
 * The chat profile itself is plain data (data/contraband/concord/chat_profiles/plunderer.json).
 */
public final class ContrabandConcordBridge {

    private ContrabandConcordBridge() {}

    public static void init() {
        ConcordSocial.registerBusyPredicate(Contraband.id("plunderer_busy"), ContrabandConcordBridge::isBusy);
        ConcordSocial.registerCue(Contraband.id("plunderer_cue"), ContrabandConcordBridge::cue);
    }

    /** Goals that are safe to hold still under: they do not re-path or drive anything. Every other running goal vetoes a chat. */
    private static boolean isIdleGoal(Goal g) {
        return g instanceof FloatGoal || g instanceof HomeAwareRandomStrollGoal
                || g instanceof LookAtPlayerGoal || g instanceof OpenDoorGoal;
    }

    private static boolean isBusy(Mob mob) {
        if (!(mob instanceof PlundererEntity p)) return false;
        if (p.isAlarmed() || p.isBellAlarmed() || p.isHiding() || p.isDecoy() || p.isMirageInvisible()
                || p.isEnraged() || p.isCaptainEngaged() || p.isCaptainHoldingBack() || p.isCrewCallForced()
                || p.isRifleTaskActive() || p.isFlurryPending() || p.isUsingSpyglass()
                || p.isBoardingRope() || p.isLaunchingBoat()
                || p.isManningCannon() || p.isRestockingBoat()
                || p.getVehicle() != null) {
            return true;
        }
        if (p.hasActiveRaid() || p.isCelebrating()) return true;
        // CRITIC U1: goals that re-path every tick (boat/captain lure/ship route/return to ship...) fight the
        // pause, so veto on any running goal that is not a known idle one instead of relying on navigation.stop().
        return p.goalSelector.getRunningGoals().anyMatch(w -> !isIdleGoal(w.getGoal()));
    }

    private static void cue(Mob mob, ChatMoment moment) {
        if (moment == ChatMoment.START && mob instanceof PlundererEntity) {
            mob.playAmbientSound();
        }
    }
}
