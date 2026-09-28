package com.temog.contraband.network;

import com.temog.contraband.Contraband;
import com.temog.contraband.content.cannonboat.ServerBoundCannonBoatControlPacket;
import com.temog.contraband.content.confetti.ConfettiBurstPacket;
import com.temog.contraband.content.pulley.PulleyStepPacket;
import com.temog.contraband.content.pulley.dev.ClientBoundDevPulleyMovePacket;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

/**
 * The {@code contraband:main} channel. Required on both sides: the exact-match predicates reject a remote side that
 * lacks the channel (NetworkRegistry.ABSENT) or offers another protocol, in both directions.
 */
public final class ContrabandNetwork {
    private ContrabandNetwork() {}

    // Bump on ANY incompatible wire change: a packet added, removed or re-indexed, or a changed direction, codec,
    // bound or meaning. Fixed indices only prevent accidental renumbering; they do not make two packet tables compatible.
    private static final String PROTOCOL = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            Contraband.id("main"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    /**
     * Called from the Contraband constructor. Packets register here with FIXED indices, one block per feature,
     * plan order; never renumber (a removed packet leaves a gap).
     */
    public static void init() {
        // B1 cannon boat
        CHANNEL.messageBuilder(ServerBoundCannonBoatControlPacket.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder(ServerBoundCannonBoatControlPacket::encode)
                .decoder(ServerBoundCannonBoatControlPacket::decode)
                .consumerMainThread(ServerBoundCannonBoatControlPacket::handle)
                .add();

        // E3
        CHANNEL.messageBuilder(ConfettiBurstPacket.class, 1, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ConfettiBurstPacket::encode)
                .decoder(ConfettiBurstPacket::decode)
                .consumerMainThread(ConfettiBurstPacket::handle)
                .add();

        // D5 dev trigger (kept even if the dev/ package is later removed from a release build: fixed index, gap is fine)
        CHANNEL.messageBuilder(ClientBoundDevPulleyMovePacket.class, 2, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ClientBoundDevPulleyMovePacket::encode)
                .decoder(ClientBoundDevPulleyMovePacket::decode)
                .consumerMainThread(ClientBoundDevPulleyMovePacket::handle)
                .add();

        // D2
        CHANNEL.messageBuilder(PulleyStepPacket.class, 3, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(PulleyStepPacket::encode)
                .decoder(PulleyStepPacket::decode)
                .consumerMainThread(PulleyStepPacket::handle)
                .add();
    }
}
