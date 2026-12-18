// F2.3 adventurer-map price fix: mirrors Supplementaries 3.9.9 common/entities/trades/RandomAdventurerMapListing.java:38 (3.1.43 :34 adds priceMax).
package com.temog.contraband.mixin.supplementaries;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.temog.contraband.content.mapmarkers.MapMarkersFeature;
import net.mehvahdjukaar.supplementaries.common.entities.trades.RandomAdventurerMapListing;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(RandomAdventurerMapListing.class)
public abstract class RandomAdventurerMapListingMixin {

    /**
     * 3.1.43 getOffer draws random.nextInt(priceMax - priceMin + 1) + priceMax, so a 6-11 listing costs 11-16. The second
     * priceMax read (the addend) becomes priceMin, as in 3.9.9. If Supplementaries 1.20 ever fixes the line, that read is
     * gone (3.1.45 did: the addend is now priceMin, so only one priceMax read remains). require = 0 lets the
     * injection silently no-op there; it cannot lower the price twice because ordinal 1 no longer exists.
     */
    // remap = false + both literal names: the Mixin AP cannot map getOffer through Moonlight's ModItemListing (F2.3 GATE-compile).
    @ModifyExpressionValue(method = {
            "getOffer(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/util/RandomSource;)Lnet/minecraft/world/item/trading/MerchantOffer;",
            "m_213663_(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/util/RandomSource;)Lnet/minecraft/world/item/trading/MerchantOffer;"},
            at = @At(value = "FIELD",
                    target = "Lnet/mehvahdjukaar/supplementaries/common/entities/trades/RandomAdventurerMapListing;priceMax:I",
                    opcode = Opcodes.GETFIELD, ordinal = 1),
            remap = false, require = 0)
    private int contraband$addPriceMinNotMax(int priceMax) {
        if (!MapMarkersFeature.priceFixActive()) return priceMax;
        return ((RandomAdventurerMapListing) (Object) this).priceMin();
    }
}
