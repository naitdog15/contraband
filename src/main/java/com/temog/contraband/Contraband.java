package com.temog.contraband;

import com.mojang.logging.LogUtils;
import com.temog.contraband.client.ContrabandClient;
import com.temog.contraband.config.ContrabandClientConfig;
import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.content.angrybirds.AngryBirdsFeature;
import com.temog.contraband.content.barnacles.BarnaclesFeature;
import com.temog.contraband.content.blackboard.BlackboardFeature;
import com.temog.contraband.content.blasttrim.BlastTrimFeature;
import com.temog.contraband.content.blockcannon.BlockCannonFeature;
import com.temog.contraband.content.breezerod.BreezeRodFeature;
import com.temog.contraband.content.bubbleblower.BubbleBlowerFeature;
import com.temog.contraband.content.bunting.BuntingFeature;
import com.temog.contraband.content.cannonboat.CannonBoatFeature;
import com.temog.contraband.content.cannonfire.CannonFireFeature;
import com.temog.contraband.content.confetti.ConfettiFeature;
import com.temog.contraband.content.flags.FlagsFeature;
import com.temog.contraband.content.flowerbox.FlowerBoxFeature;
import com.temog.contraband.content.flute.FluteFeature;
import com.temog.contraband.content.galleon.GalleonFeature;
import com.temog.contraband.content.grouper.GrouperFeature;
import com.temog.contraband.content.lunchbasket.LunchBasketFeature;
import com.temog.contraband.content.mapmarkers.MapMarkersFeature;
import com.temog.contraband.content.netheritedoor.NetheriteDoorFeature;
import com.temog.contraband.content.pignata.PignataFeature;
import com.temog.contraband.content.plunderer.PlundererCannonsFeature;
import com.temog.contraband.content.plunderer.PlundererFeature;
import com.temog.contraband.content.plunderer.PlundererParrotsFeature;
import com.temog.contraband.content.pulley.ContinuousPulleysFeature;
import com.temog.contraband.content.pulley.PulleyFeature;
import com.temog.contraband.content.raiderboats.PillagerCannonBoatFeature;
import com.temog.contraband.content.raiderboats.RaiderBoatsFeature;
import com.temog.contraband.content.roadsign.RoadSignTweaksFeature;
import com.temog.contraband.content.rope.RopeFeature;
import com.temog.contraband.content.smallfixes.SmallFixesFeature;
import com.temog.contraband.content.soap.SoapFeature;
import com.temog.contraband.content.spiderhead.SpiderHeadFeature;
import com.temog.contraband.core.worldgen.CoreWorldgenFeature;
import com.temog.contraband.data.FlagCondition;
import com.temog.contraband.hooks.TagReloadHooks;
import com.temog.contraband.network.ContrabandNetwork;
import com.temog.contraband.registry.ContrabandCreativeTabs;
import com.temog.contraband.registry.ContrabandRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLEnvironment;
import org.slf4j.Logger;

/**
 * Entry point for <b>Contraband</b> - a Supplementaries add-on that smuggles newer Supplementaries
 * content back into 1.20.1, starting with the pirates.
 *
 * <p>Supplementaries and Moonlight are hard dependencies (see mods.toml), so their classes may be
 * used from common code without a presence check.
 */
@Mod(Contraband.MODID)
public class Contraband {

    /** Must stay in sync with {@code mod_id} in gradle.properties and the modId in mods.toml. */
    public static final String MODID = "contraband";

    /**
     * Namespace used only for the two config toml FILE NAMES (never for registry names, {@link #MODID}, or
     * anything else) so they sort next to Supplementaries' own {@code supplementaries-common.toml} /
     * {@code supplementaries-client.toml} in the config folder: {@code supplementaries-contraband-common.toml}
     * and {@code supplementaries-contraband-client.toml}. Moonlight's {@code ConfigBuilder} derives a toml
     * filename as {@code <namespace>-<path>.toml} (see {@code ConfigSpecWrapper}), so producing that exact
     * name needs a full {@code ResourceLocation}, not the {@code ConfigBuilder.create(String modId, ConfigType)}
     * shorthand (which reuses {@link #MODID} as the namespace and would give {@code contraband-common.toml}).
     * This string only has to be unique among installed mods' config namespaces - it must NOT equal
     * {@code "supplementaries"}: that namespace is also the config-sync/lookup key in Moonlight's
     * {@code ConfigSpec.CONFIG_STORAGE} map and in its {@code SyncConfigsMessage}, and reusing it would
     * silently collide with (and corrupt) the real Supplementaries mod's own tracked config spec.
     * Contraband's own code never looks its config up by this string (always through {@code ContrabandConfig
     * .SPEC} / {@code ContrabandClientConfig.SPEC} directly), so nothing else depends on it.
     */
    public static final String CONFIG_FILE_NAMESPACE = "supplementaries-contraband";

    public static final Logger LOGGER = LogUtils.getLogger();

    @SuppressWarnings("removal")
    public Contraband() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();

        // 1. Config first: features read values during registration (CONVENTIONS s6).
        ContrabandConfig.init();
        if (FMLEnvironment.dist.isClient()) ContrabandClientConfig.init();

        // 2. Shared services.
        ContrabandRegistries.register(modBus);
        ContrabandNetwork.init();
        modBus.addListener(FlagCondition::onRegister);
        ContrabandCreativeTabs.init(modBus);
        TagReloadHooks.init(modBus);

        // 3. Features, one line each, in REVIEWED-PLAN order (HEAD integration step adds them).
        RopeFeature.init(modBus);
        SoapFeature.init(modBus);
        NetheriteDoorFeature.init(modBus);
        FlowerBoxFeature.init(modBus);
        BubbleBlowerFeature.init(modBus);
        MapMarkersFeature.init(modBus);
        BlackboardFeature.init(modBus);
        GrouperFeature.init(modBus);
        AngryBirdsFeature.init(modBus);
        BarnaclesFeature.init(modBus);
        BlastTrimFeature.init(modBus);
        FlagsFeature.init(modBus);
        CannonFireFeature.init(modBus);   // B3
        BlockCannonFeature.init(modBus);   // B2s
        CannonBoatFeature.init(modBus);   // B1
        PlundererFeature.init(modBus);   // A1
        PlundererParrotsFeature.init(modBus);   // A5
        RaiderBoatsFeature.init(modBus);   // A3a
        PillagerCannonBoatFeature.init(modBus);   // A3b
        CoreWorldgenFeature.init(modBus);   // C2
        GalleonFeature.init(modBus);   // C1
        PlundererCannonsFeature.init(modBus);   // A2c
        PignataFeature.init(modBus);   // E4
        BreezeRodFeature.init(modBus);   // E6a
        SpiderHeadFeature.init(modBus);   // E2
        BuntingFeature.init(modBus);   // E9
        ConfettiFeature.init(modBus);   // E3
        FluteFeature.init(modBus);   // F1.7
        SmallFixesFeature.init(modBus);   // F1.6
        LunchBasketFeature.init(modBus);   // F1.1
        PulleyFeature.init(modBus);   // D5 (D2 extends the same init)
        ContinuousPulleysFeature.init(modBus);   // D2
        RoadSignTweaksFeature.init(modBus);   // C4

        // 4. Client bootstrap.
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ContrabandClient.init(modBus));

        modBus.addListener(Contraband::commonSetup);
        LOGGER.info("[Contraband] Construct complete");
    }

    private static void commonSetup(final FMLCommonSetupEvent event) {
        // Optional chat bridge: the bridge class is only ever loaded when nml_concord is present.
        if (ModList.get().isLoaded("nml_concord")) {
            event.enqueueWork(com.temog.contraband.compat.ContrabandConcordBridge::init);
        }
        // Optional structure-owner bridge: its own guard (NML, not Concord).
        if (ModList.get().isLoaded("notminelegacy")) {
            event.enqueueWork(com.temog.contraband.compat.ContrabandNmlBridge::init);
        }
        LOGGER.info("[Contraband] Common setup complete");
    }

    /** Convenience for building {@code contraband:<path>} resource locations. */
    public static ResourceLocation id(String path) {
        return new ResourceLocation(MODID, path);
    }
}
