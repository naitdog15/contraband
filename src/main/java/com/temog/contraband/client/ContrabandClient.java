package com.temog.contraband.client;

import com.temog.contraband.client.barnacles.BarnaclesClient;
import com.temog.contraband.client.blockcannon.BlockCannonClient;
import com.temog.contraband.client.breezerod.BreezeRodClient;
import com.temog.contraband.client.bubbleblower.BubbleBlowerClient;
import com.temog.contraband.client.cannonboat.CannonBoatClient;
import com.temog.contraband.client.configured.ConfiguredCompat;
import net.minecraftforge.fml.ModList;
import com.temog.contraband.client.confetti.ConfettiClient;
import com.temog.contraband.client.flute.FluteClient;
import com.temog.contraband.client.lunchbasket.LunchBasketClient;
import com.temog.contraband.client.pignata.PignataClient;
import com.temog.contraband.client.plunderer.PlundererClient;
import com.temog.contraband.client.pulley.PulleyClient;
import com.temog.contraband.client.spiderhead.SpiderHeadClient;
import net.minecraftforge.eventbus.api.IEventBus;

/** Client bootstrap: renderers, layers, colours, overlays, particle providers. */
public final class ContrabandClient {
    private ContrabandClient() {}

    /** Reached only through DistExecutor from the Contraband constructor. One <Feature>Client.init line per feature. */
    public static void init(IEventBus modBus) {
        BubbleBlowerClient.init(modBus);
        BarnaclesClient.init(modBus);
        BlockCannonClient.init(modBus);   // B2s
        CannonBoatClient.init(modBus);   // B1
        PlundererClient.init(modBus);   // A1
        PignataClient.init(modBus);   // E4
        BreezeRodClient.init(modBus);   // E6a
        SpiderHeadClient.init(modBus);   // E2
        ConfettiClient.init(modBus);   // E3
        FluteClient.init(modBus);   // F1.7
        LunchBasketClient.init(modBus);   // F1.1
        PulleyClient.init(modBus);   // D5
        // Guard HERE, not only inside ConfiguredCompat: verifying that class loads Moonlight's
        // CustomConfigSelectScreen (its lambda returns one as a Screen), which extends a Configured class, so the class
        // must never be loaded when "configured" is absent.
        if (ModList.get().isLoaded("configured")) ConfiguredCompat.init();
    }
}
