// New (Contraband), behaviour reference Supplementaries 3.9.9 common/events/ServerEvents.java:233-244: own
// implementation using Forge LivingDropsEvent + an explicit doMobLoot check instead of NeoForge LivingDeathEvent
// (HEAD decision, spec correction 5) (Supplementaries Team License 1.5; redistribution permitted by the owner, see
// README credits).
package com.temog.contraband.content.spiderhead;

import com.temog.contraband.config.ContrabandConfig;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.entity.living.LivingDropsEvent;

public final class SpiderHeadEvents {
    private SpiderHeadEvents() {}

    public static void onLivingDrops(LivingDropsEvent event) {
        LivingEntity victim = event.getEntity();
        if (!(victim instanceof Spider)) return;                               // includes CaveSpider (upstream parity)
        if (!ContrabandConfig.SpiderHead.ENABLED.get()) return;
        Level level = victim.level();
        if (level.isClientSide() || !level.getGameRules().getBoolean(GameRules.RULE_DOMOBLOOT)) return;
        if (event.getSource().getEntity() instanceof Creeper creeper && creeper.canDropMobsSkull()) {
            creeper.increaseDroppedSkulls();
            ItemEntity drop = new ItemEntity(level, victim.getX(), victim.getY(), victim.getZ(),
                    new ItemStack(SpiderHeadRegistry.SPIDER_HEAD_ITEM.get()));
            drop.setDefaultPickUpDelay();                                      // as Entity.spawnAtLocation
            event.getDrops().add(drop);
        }
    }
}
