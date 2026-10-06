package com.temog.contraband.content.plunderer;

import com.temog.contraband.Contraband;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;

import java.util.Locale;

/** Plunderer flavours of the single contraband:plunderer entity type. CAPTAIN is unique: never randomly rolled. */
public enum PlundererVariant {
    PLUNDERER(2), CUTTHROAT(3), GUNNER(3), BRUTE(2), LOOKOUT(2), CAPTAIN(0);

    private final String id;
    private final ResourceLocation texture;
    private final int rollWeight;

    PlundererVariant(int rollWeight) {
        this.id = this.name().toLowerCase(Locale.ROOT);
        // The classic plunderer keeps the unsuffixed texture.
        this.texture = Contraband.id(this.id.equals("plunderer")
                ? "textures/entity/plunderer.png" : "textures/entity/plunderer_" + this.id + ".png");
        this.rollWeight = rollWeight;
    }

    public String id() { return this.id; }
    public ResourceLocation texture() { return this.texture; }
    public int rollWeight() { return this.rollWeight; }

    /** Unknown id falls back to the classic plunderer. */
    public static PlundererVariant byId(String id) {
        for (PlundererVariant v : values()) if (v.id.equals(id)) return v;
        return PLUNDERER;
    }

    /** True if {@code id} names a variant (byId alone can't tell a typo from "plunderer"). */
    public static boolean isKnown(String id) {
        for (PlundererVariant v : values()) if (v.id.equals(id)) return true;
        return false;
    }

    public static PlundererVariant roll(RandomSource random) {
        int total = 0;
        for (PlundererVariant v : values()) total += v.rollWeight;
        int r = random.nextInt(total);
        for (PlundererVariant v : values()) {
            r -= v.rollWeight;
            if (r < 0) return v;
        }
        return PLUNDERER;
    }
}
