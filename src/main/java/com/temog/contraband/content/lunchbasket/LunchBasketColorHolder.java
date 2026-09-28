// F1.1: duck interface implemented on Supplementaries' LunchBoxBlockTile by LunchBoxBlockTileMixin (translation
// spec s3.2); read by LunchBoxBlockMixin (setPlacedBy, saveTileToItem) and by the client block colour.
package com.temog.contraband.content.lunchbasket;

public interface LunchBasketColorHolder {
    /** 24-bit RGB, or LunchBasketDye.NO_COLOR. */
    int contraband$getColor();

    /** Sets the colour (NO_COLOR clears it) and marks the block entity changed. Server-authoritative. */
    void contraband$setColor(int rgb);
}
