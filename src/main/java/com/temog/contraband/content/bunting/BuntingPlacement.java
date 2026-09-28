// E9: colour-aware StandingAndWallBlockItem(ceiling, wall, UP) for supplementaries:bunting (mirrors H/reg/RegUtils.java:175-177, MC StandingAndWallBlockItem.java:27-45)
package com.temog.contraband.content.bunting;

import net.mehvahdjukaar.moonlight.api.item.additional_placements.AdditionalItemPlacement;
import net.mehvahdjukaar.supplementaries.common.items.BuntingItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.DirectionalPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraftforge.registries.RegistryObject;
import org.jetbrains.annotations.Nullable;

public final class BuntingPlacement extends AdditionalItemPlacement {

    public BuntingPlacement() {
        // Moonlight needs one non-air block (AdditionalItemPlacementsAPI.java:109-115) and maps it to the item in
        // Item.BY_BLOCK (:112). Constructed inside the registration listener, after block registration.
        super(BuntingRegistry.CEILING.get(DyeColor.WHITE).get());
    }

    /** Player right-click (Moonlight ItemMixin -> here). */
    @Override
    public InteractionResult overrideUseOn(UseOnContext ctx, @Nullable FoodProperties food) {
        if (!BuntingFeature.enabled() || ctx.getPlayer() == null) return InteractionResult.PASS;
        BlockState chosen = choose(new BlockPlaceContext(ctx));   // same context BlockItem.useOn builds (BlockItem.java:46)
        if (chosen == null) return InteractionResult.PASS;        // item not used; vanilla continues (Item.useOn -> PASS)
        // BlockPlacerItem.useOn -> BlockItem.place: canPlace, placeBlock, sound, PLACED_BLOCK trigger, shrink unless
        // creative (MC BlockItem.java:55-100). chosen.getBlock().getStateForPlacement(ctx) recomputes the same state.
        return getBlockPlacer().mimicUseOn(ctx, chosen.getBlock(), null);
    }

    /** Slingshot impact (src120 ItemsUtil.java:52-58 <- SlingshotProjectileEntity.java:215-218). */
    @Override
    public InteractionResult overridePlace(BlockPlaceContext ctx) {
        if (!BuntingFeature.enabled() || !hasLook(ctx)) return InteractionResult.PASS;
        BlockState chosen = choose(ctx);
        if (chosen == null) return InteractionResult.PASS;
        return getBlockPlacer().mimicPlace(ctx, chosen.getBlock(), null);
    }

    /** Only BlockItems reach this through Moonlight's BlockItemMixin; overridden so no caller ever gets white-ceiling-by-default. */
    @Nullable
    @Override
    public BlockState overrideGetPlacementState(BlockPlaceContext ctx) {
        if (!BuntingFeature.enabled() || !hasLook(ctx)) return null;
        return choose(ctx);
    }

    /**
     * MC StandingAndWallBlockItem#getPlacementState with wallBlock = WALL[c], block = CEILING[c], attachment = UP:
     * walk the nearest-look directions (clicked face first, BlockPlaceContext.java:55-70), skip DOWN, UP -> ceiling
     * state, horizontal -> the wall block's own choice; first state that survives wins.
     */
    @Nullable
    static BlockState choose(BlockPlaceContext ctx) {
        DyeColor color = BuntingItem.getColor(ctx.getItemInHand());       // NBT "Color", default WHITE
        RegistryObject<BuntingCeilingBlock> c = BuntingRegistry.CEILING.get(color);
        RegistryObject<BuntingWallBlock> w = BuntingRegistry.WALL.get(color);
        if (c == null || w == null) return null;                         // defensive: a non-vanilla DyeColor
        LevelReader level = ctx.getLevel();
        BlockPos pos = ctx.getClickedPos();
        BlockState wallState = w.get().getStateForPlacement(ctx);
        for (Direction d : ctx.getNearestLookingDirections()) {
            if (d == Direction.DOWN) continue;                           // attachmentDirection.getOpposite()
            BlockState s = d == Direction.UP ? c.get().getStateForPlacement(ctx) : wallState;
            if (s != null && s.canSurvive(level, pos)) {
                return level.isUnobstructed(s, pos, CollisionContext.empty()) ? s : null;
            }
        }
        return null;
    }

    /** BlockPlaceContext#getNearestLookingDirections dereferences the player (Direction.java:66-68); DirectionalPlaceContext overrides it (:36). */
    private static boolean hasLook(BlockPlaceContext ctx) {
        return ctx.getPlayer() != null || ctx instanceof DirectionalPlaceContext;
    }
}
