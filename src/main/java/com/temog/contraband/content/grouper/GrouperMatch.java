// Ported from Supplementaries 3.9.9 net/mehvahdjukaar/supplementaries/common/block/ModBlockProperties.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.content.grouper;

import net.minecraft.util.StringRepresentable;

/** The grouper's output: none 0, partial 7, full 15. The serialized names are the blockstate JSON's match values. */
public enum GrouperMatch implements StringRepresentable {
    NONE("none", 0),
    PARTIAL("partial", 7),
    FULL("full", 15);

    private final String name;
    public final int power;

    GrouperMatch(String name, int power) {
        this.name = name;
        this.power = power;
    }

    @Override
    public String getSerializedName() {
        return this.name;
    }
}
