// New (Contraband): plain BlockItem plus Moonlight's client item-renderer hook (adapted from Supplementaries
// 3.9.9's ModRegistry.regBlockItem + reg/ClientRegistry ItemRendererEvent registration for pignata).
package com.temog.contraband.content.pignata;

import com.temog.contraband.client.pignata.PignataItemRenderer;
import net.mehvahdjukaar.moonlight.api.client.ICustomItemRendererProvider;
import net.mehvahdjukaar.moonlight.api.client.ItemStackRenderer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

import java.util.function.Supplier;

/**
 * A dedicated-server never loads {@link PignataItemRenderer}: Forge only calls {@code Item.initializeClient} on the
 * client ({@code Item.java:400-408}), and Moonlight's Forge {@code ItemMixin} resolves this factory lazily through a
 * {@code NonNullLazy}, so the method reference here is linked only when {@link #getRendererFactory()} actually runs
 * (CONVENTIONS s14 exception; same pattern as Supplementaries 1.20's {@code EndermanHeadItem}). Do not also override
 * Forge's {@code initializeClient}: Moonlight's mixin already calls the consumer.
 */
public class PignataItem extends BlockItem implements ICustomItemRendererProvider {
    public PignataItem(Block block, Item.Properties props) {
        super(block, props);
    }

    @Override
    public Supplier<ItemStackRenderer> getRendererFactory() {
        return PignataItemRenderer::new;
    }
}
