// Mirrors Supplementaries' own net/mehvahdjukaar/supplementaries/integration/forge/configured/ModConfigScreen.java
// (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits), trimmed to the
// bare minimum: CustomConfigScreen is abstract (onSave/createSubScreen), so a concrete subclass is required, but
// Contraband has no per-category icon table to seed.
package com.temog.contraband.client.configured;

import com.mrcrayfish.configured.api.IModConfig;
import net.mehvahdjukaar.moonlight.api.integration.configured.CustomConfigScreen;
import net.mehvahdjukaar.moonlight.api.integration.configured.CustomConfigSelectScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * Contraband's "Configured" mod edit screen. Only ever constructed from inside {@link ConfiguredCompat}, which is
 * itself only reached when the "configured" mod is loaded (see that class for the class-loading isolation this
 * relies on).
 */
public class ContrabandConfigScreen extends CustomConfigScreen {

    public ContrabandConfigScreen(CustomConfigSelectScreen parent, IModConfig config) {
        super(parent, config);
    }

    public ContrabandConfigScreen(String modId, ItemStack mainIcon, ResourceLocation background, Component title,
                                   net.minecraft.client.gui.screens.Screen parent, IModConfig config) {
        super(modId, mainIcon, background, title, parent, config);
    }

    @Override
    public void onSave() {
        // no cross-config sync hook needed yet (CONVENTIONS: config gates behaviour, not registration)
    }

    @Override
    public CustomConfigScreen createSubScreen(Component title) {
        return new ContrabandConfigScreen(this.modId, this.mainIcon, this.background, title, this, this.config);
    }
}
