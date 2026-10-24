// Captain mini-boss: dismissal of any crew an old save still carries. The Plunderlord no longer summons crew (owner ruling).
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.content.plunderer.PlundererEntity;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;

import java.util.UUID;

public final class CaptainCrew {
    private CaptainCrew() {}

    /** Captain died: every crew member he summoned (old saves only) vanishes with a puff and no loot. */
    public static void dismiss(PlundererEntity captain) {
        if (!(captain.level() instanceof ServerLevel level)) return;
        UUID id = captain.getUUID();
        for (PlundererEntity crew : level.getEntitiesOfClass(PlundererEntity.class,
                captain.getBoundingBox().inflate(64.0), e -> e != captain && id.equals(e.getCrewOwner()))) {
            level.sendParticles(ParticleTypes.POOF, crew.getX(), crew.getY() + 1.0, crew.getZ(), 8, 0.3, 0.5, 0.3, 0.02);
            crew.discard();
        }
    }
}
