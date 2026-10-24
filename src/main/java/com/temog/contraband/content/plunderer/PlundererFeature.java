// A1 translation spec (docs/translation/A1.md) s3 item 5. Attribute registration, spawn-placement registration
// (Pillager's spawn rule + the plunderer flag gate, checked at call time per CONVENTIONS s6), and the creative-tab
// entry. Written (not ported): no upstream counterpart uses Forge's SpawnPlacementRegisterEvent.
package com.temog.contraband.content.plunderer;

import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.content.plunderer.alarm.ShipBellEvents;
import com.temog.contraband.content.plunderer.goal.CaptainSounds;
import com.temog.contraband.content.plunderer.weapon.PlundererWeaponFeature;
import com.temog.contraband.registry.ContrabandCreativeTabs;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.PatrollingMonster;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.event.entity.SpawnPlacementRegisterEvent;
import net.minecraftforge.eventbus.api.IEventBus;

public final class PlundererFeature {
    private PlundererFeature() {}

    public static void init(IEventBus modBus) {
        PlundererRegistry.init();
        CaptainSounds.init();   // plunderer v2 lord lane: Plunderlord + shadow-step sounds, before RegisterEvent
        modBus.addListener(PlundererFeature::onAttributes);
        modBus.addListener(PlundererFeature::onSpawnPlacements);
        ContrabandCreativeTabs.addAfter(CreativeModeTabs.SPAWN_EGGS, () -> Items.PILLAGER_SPAWN_EGG,
                PlundererRegistry.PLUNDERER_SPAWN_EGG, PlundererFeature::enabled);
        PlundererWeaponFeature.init(modBus);
        MinecraftForge.EVENT_BUS.addListener(OwnedBoatEvents::onAttackEntity);
        MinecraftForge.EVENT_BUS.addListener(OwnedBoatEvents::onProjectileImpact);
        MinecraftForge.EVENT_BUS.addListener(OwnedBoatEvents::onExplosionDetonate);
        MinecraftForge.EVENT_BUS.addListener(OwnedBoatEvents::onEntityJoinLevel);
        MinecraftForge.EVENT_BUS.addListener(OwnedBoatEvents::onEntityLeaveLevel);
        MinecraftForge.EVENT_BUS.addListener(ShipBellEvents::onVanillaGameEvent);   // W5: player-rung galleon bell
    }

    public static boolean enabled() { return ContrabandConfig.Plunderer.ENABLED.get(); }

    private static void onAttributes(EntityAttributeCreationEvent event) {
        event.put(PlundererRegistry.PLUNDERER.get(), PlundererEntity.createAttributes().build());
    }

    private static void onSpawnPlacements(SpawnPlacementRegisterEvent event) {
        event.register(PlundererRegistry.PLUNDERER.get(), SpawnPlacements.Type.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, PlundererFeature::checkPlundererSpawnRules,
                SpawnPlacementRegisterEvent.Operation.REPLACE);
    }

    static boolean checkPlundererSpawnRules(EntityType<PlundererEntity> type, ServerLevelAccessor level,
                                            MobSpawnType reason, BlockPos pos, RandomSource random) {
        return enabled() && PatrollingMonster.checkPatrollingMonsterSpawnRules(type, level, reason, pos, random);
    }
}
