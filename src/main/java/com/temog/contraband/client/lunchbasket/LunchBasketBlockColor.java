// Ported from Supplementaries 3.9.9 client/renderers/color/LunchBasketColor.java (Supplementaries Team License
// 1.5; redistribution permitted by the owner, see README credits). Translation spec s3.9.
package com.temog.contraband.client.lunchbasket;

import com.temog.contraband.content.lunchbasket.LunchBasketColorHolder;
import com.temog.contraband.content.lunchbasket.LunchBasketDye;
import net.minecraft.client.color.block.BlockColor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public class LunchBasketBlockColor implements BlockColor {
    @Override
    public int getColor(BlockState state, @Nullable BlockAndTintGetter level, @Nullable BlockPos pos, int tintIndex) {
        if (tintIndex != 1) return -1;
        if (level != null && pos != null && level.getBlockEntity(pos) instanceof LunchBasketColorHolder h) {
            int c = h.contraband$getColor();
            if (c != LunchBasketDye.NO_COLOR) return c;
        }
        return LunchBasketDye.DEFAULT_CLOTH_COLOR;   // upstream returns 0 (black); see spec s1.3
    }
}
