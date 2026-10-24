// New (DESIGN2 s6.4). Raises the galleon alarm: every Plunderer aboard learns where intruders are (AlarmIntruderTargetGoal)
// and comes up on deck (RallyToDeckGoal). Transient on purpose; nothing is saved.
package com.temog.contraband.content.plunderer.alarm;

import com.temog.contraband.content.galleon.GalleonShips;
import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.content.plunderer.PlundererVariant;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BellAttachType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class ShipAlarm {
    private ShipAlarm() {}

    public static final int ALARM_TICKS = 600;               // 30 s of through-wall awareness
    public static final int REVEAL_TICKS = 200;              // player ring: crew glows 10 s
    public static final int PLAYER_RING_COOLDOWN = 200;      // per ship
    public static final int CAPTAIN_GLOW_IMMUNE_TICKS = 160; // covers 3 rings + vanilla's 45-tick resonance delay
    public static final int BOX_INFLATE = 2;
    private static final float[] BOSUN_PITCH = {1.33F, 1.78F, 2.0F, 1.5F};
    private static final double HOME_REACH = 48.0D;

    /** Returns false (did nothing) when rally is not on a galleon. rally = the bell, or the Captain's feet (PIPE). */
    public static boolean raise(ServerLevel level, BlockPos rally, int deckY, @Nullable Entity ringer, boolean revealCrew, boolean bellStrike) {
        StructureStart ship = GalleonShips.shipWithPieceAt(level, rally);
        if (ship == null) ship = GalleonShips.shipAt(level, rally);   // PIPE mode: rally is not a bell
        if (ship == null) return false;
        long now = level.getGameTime();
        BoundingBox box = ship.getBoundingBox().inflatedBy(BOX_INFLATE);
        GalleonShips.info(level, ship).lastAlarmTick = now;
        Vec3 rallyCentre = Vec3.atCenterOf(rally);
        List<PlundererEntity> crew = level.getEntitiesOfClass(PlundererEntity.class, AABB.of(box).inflate(32.0D), e -> {
            if (!e.isAlive() || e.isDecoy()) return false;   // mirage decoys are not crew
            BlockPos home = e.getShipHomePos();
            // Aboard counts, unless homed to a different ship (two close galleons must not overwrite each other's alarm).
            if (box.isInside(e.blockPosition())) return home == null || box.isInside(home);
            return home != null && box.isInside(home) && e.distanceToSqr(rallyCentre) <= HOME_REACH * HOME_REACH;
        });
        for (PlundererEntity e : crew) {
            e.raiseAlarm(rally, deckY, box, now + ALARM_TICKS, bellStrike);
            if (ringer instanceof PlundererEntity) e.setBellGlowImmuneUntil(now + CAPTAIN_GLOW_IMMUNE_TICKS);
            // The invisible Plunderlord keeps his mirage: a player ring must not make him glow.
            if (revealCrew && !(e.getVariant() == PlundererVariant.CAPTAIN && e.isInvisible())) {
                e.setBellGlowImmuneUntil(0L);
                e.addEffect(new MobEffectInstance(MobEffects.GLOWING, REVEAL_TICKS, 0, false, false));
            }
        }
        // Telegraph: a few crew whoop (vanilla celebrate sound) so the player hears the ship wake up.
        for (int i = 0; i < Math.min(3, crew.size()); i++) {
            PlundererEntity e = crew.get(i);
            level.playSound(null, e.getX(), e.getY(), e.getZ(), e.getCelebrateSound(), SoundSource.HOSTILE, 1.5F, 1.0F);
        }
        return true;
    }

    /** Feet Y of the deck a bell is rung from: FLOOR = bell y, SINGLE/DOUBLE_WALL = bell y - 1, CEILING = bell y - 2. */
    public static int bellDeckY(BlockState bellState, BlockPos bell) {
        BellAttachType type = bellState.getValue(BellBlock.ATTACHMENT);
        return switch (type) {
            case FLOOR -> bell.getY();
            case CEILING -> bell.getY() - 2;
            default -> bell.getY() - 1;
        };
    }

    /**
     * Feet Y of the deck a bell is rung from, read from the world: the highest standable cell beside the bell within two
     * blocks below it (a wall bell in the galleon hangs at head height, so this is bell y - 1 there, bell y on a bell
     * mounted at foot level). Falls back to the attachment formula when nothing standable is found.
     */
    public static int bellDeckY(Level level, BlockState bellState, BlockPos bell) {
        BlockPos.MutableBlockPos feet = new BlockPos.MutableBlockPos();
        for (int dy = 0; dy >= -2; dy--) {
            for (Direction d : Direction.Plane.HORIZONTAL) {
                feet.set(bell.getX() + d.getStepX(), bell.getY() + dy, bell.getZ() + d.getStepZ());
                if (!level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()) continue;
                if (!level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()) continue;
                BlockState below = level.getBlockState(feet.below());
                if (!below.getCollisionShape(level, feet.below()).isEmpty() && below.getFluidState().isEmpty()
                        && below.getCollisionShape(level, feet.below()).max(Direction.Axis.Y) >= 0.5D) return feet.getY();
            }
        }
        return bellDeckY(bellState, bell);
    }

    /** One note of the Captain's "bosun call" (step 0..3, played by the caller at its own ticks 0, 4, 8, 14). */
    public static void playBosunCall(ServerLevel level, Vec3 pos, int step) {
        level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.NOTE_BLOCK_FLUTE.value(), SoundSource.HOSTILE, 3.0F,
                BOSUN_PITCH[Math.floorMod(step, BOSUN_PITCH.length)]);
    }
}
