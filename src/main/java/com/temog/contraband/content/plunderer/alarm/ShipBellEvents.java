// New (DESIGN2 s6.5). A player ringing a bell on a galleon raises the ship alarm and makes the crew glow. No mixin:
// BellBlock.attemptToRing emits BLOCK_CHANGE (with the ringer as cause) for clicks, arrows and redstone alike.
package com.temog.contraband.content.plunderer.alarm;

import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.content.galleon.GalleonShips;
import com.temog.contraband.content.plunderer.PlundererEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraftforge.event.VanillaGameEvent;

public final class ShipBellEvents {
    private ShipBellEvents() {}

    public static void onVanillaGameEvent(VanillaGameEvent e) {
        if (e.getVanillaEvent() != GameEvent.BLOCK_CHANGE || !(e.getLevel() instanceof ServerLevel level)) return;
        BlockPos pos = BlockPos.containing(e.getEventPosition());
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof BellBlock)) return;
        if (!ContrabandConfig.Plunderer.ENABLED.get() || !ContrabandConfig.Plunderer.SHIP_BELL_REVEAL.get()) return;
        Entity cause = e.getCause();
        if (cause instanceof PlundererEntity) return;   // the Captain calls ShipAlarm himself
        Entity ringer = cause instanceof Player p && !p.isSpectator() ? p : null;
        if (ringer == null) {
            // Redstone-powered rings only: credit the nearest player within 16 blocks. A projectile or entity ring
            // (for example the crew's own gunfire) is not a player's doing.
            if (cause != null || !level.hasNeighborSignal(pos)) return;
            ringer = level.getNearestPlayer(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 16.0D,
                    en -> !en.isSpectator());
            if (ringer == null) return;
        }
        StructureStart ship = GalleonShips.shipWithPieceAt(level, pos);
        if (ship == null) return;   // village bells behave as vanilla
        GalleonShips.ShipInfo info = GalleonShips.info(level, ship);
        long now = level.getGameTime();
        if (now - info.lastPlayerAlarmTick < ShipAlarm.PLAYER_RING_COOLDOWN) return;
        info.lastPlayerAlarmTick = now;
        ShipAlarm.raise(level, pos, ShipAlarm.bellDeckY(level, state, pos), ringer, true, true);
    }
}
