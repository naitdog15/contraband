// New (Contraband): item split out of upstream's plain StandingAndWallBlockItem registration; renderer-hook pattern
// from Supplementaries 1.20.1's EndermanHeadItem (Supplementaries Team License 1.5; redistribution permitted by the
// owner, see README credits).
package com.temog.contraband.content.spiderhead;

import com.temog.contraband.client.spiderhead.SpiderHeadItemRenderer;
import net.mehvahdjukaar.moonlight.api.client.ICustomItemRendererProvider;
import net.mehvahdjukaar.moonlight.api.client.ItemStackRenderer;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.StandingAndWallBlockItem;
import net.minecraft.world.level.block.Block;

import java.util.function.Supplier;

/**
 * A dedicated server never loads {@link SpiderHeadItemRenderer}: Forge only calls {@code Item.initializeClient} on
 * the client, and Moonlight's Forge {@code ItemMixin} resolves this factory lazily, so the method reference here is
 * linked only when {@link #getRendererFactory()} actually runs (CONVENTIONS s14 exception; same pattern as
 * Supplementaries 1.20.1's {@code EndermanHeadItem}). Do not also override Forge's {@code initializeClient}: Moonlight's
 * mixin already calls the consumer.
 */
public class SpiderHeadItem extends StandingAndWallBlockItem implements ICustomItemRendererProvider {
    public SpiderHeadItem(Block standing, Block wall, Item.Properties props) {
        super(standing, wall, props, Direction.DOWN);
    }

    @Override
    public Supplier<ItemStackRenderer> getRendererFactory() {
        return SpiderHeadItemRenderer::new;   // client class; linked lazily, only when Moonlight's client hook calls this
    }
}
