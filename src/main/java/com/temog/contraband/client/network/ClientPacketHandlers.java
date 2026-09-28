package com.temog.contraband.client.network;

import com.temog.contraband.client.confetti.ConfettiParticleSpawner;
import com.temog.contraband.content.confetti.ConfettiBurstPacket;
import com.temog.contraband.content.pulley.PulleyStepPacket;
import com.temog.contraband.content.pulley.dev.ClientBoundDevPulleyMovePacket;
import com.temog.contraband.content.pulley.dev.DevPulleyMove;
import com.temog.contraband.client.pulley.PulleyStepClient;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;

/** Client-side bodies of server-to-client packets. */
public final class ClientPacketHandlers {
    private ClientPacketHandlers() {}

    // one static method per S2C packet, called via DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPacketHandlers.x(msg))

    // E3. Also the entry point for the user's own local burst (ConfettiPopperUse), so both paths share one body.
    public static void confettiBurst(ConfettiBurstPacket msg) {
        ConfettiParticleSpawner.spawn(msg);
    }

    // D5 dev trigger: run the same single-block move on the client that the server just ran.
    public static void devPulleyMove(ClientBoundDevPulleyMovePacket msg) {
        Level level = Minecraft.getInstance().level;
        if (level != null) DevPulleyMove.run(level, msg.src(), msg.dir(), msg.ticks(), msg.mode());
    }

    // D2
    public static void pulleyStep(PulleyStepPacket msg) {
        PulleyStepClient.execute(msg);
    }
}
