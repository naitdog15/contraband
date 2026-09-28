package com.temog.contraband.mixin.supplementaries;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.temog.contraband.config.ContrabandConfig;
import net.mehvahdjukaar.supplementaries.common.items.FluteItem;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

// F1.7: unbound-flute toggle; wraps the scan at Supplementaries 3.1.43 FluteItem.use (src120 common/items/FluteItem.java:130), mirrors H FluteItem.java:136.
@Mixin(FluteItem.class)
public abstract class FluteItemMixin {
    @WrapOperation(
            method = "use",   // overrides vanilla Item.use -> remapped (m_7203_, output.srg:87194)
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/level/Level;getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;"))
                    // vanilla member -> remapped (m_6249_, output.srg:88942)
    private List<Entity> contraband$gateUnboundScan(Level level, @Nullable Entity except, AABB box,
                                                    Predicate<? super Entity> filter, Operation<List<Entity>> original) {
        if (ContrabandConfig.Flute.ENABLED.get() && !ContrabandConfig.Flute.UNBOUND.get()) {
            return new ArrayList<>();          // loop at :131 sees nothing; song and cooldown (:138) unchanged
        }
        return original.call(level, except, box, filter);
    }
}
