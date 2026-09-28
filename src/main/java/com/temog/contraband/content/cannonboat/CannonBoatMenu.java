// Ported from Supplementaries 3.1.43 common/inventories/CannonContainerMenu.java (Supplementaries Team License 1.5;
// redistribution permitted by the owner, see README credits): same slot layout (slot 0 at 38,35; slot 1 at 85,35;
// player inventory at 8+18x,84+18y; hotbar at y=142; same quickMoveStack), over a plain Container instead of the
// 1.20.1 CannonBlockTile. B1 translation spec s3.5.
package com.temog.contraband.content.cannonboat;

import net.mehvahdjukaar.supplementaries.common.inventories.DelegatingSlot;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public class CannonBoatMenu extends AbstractContainerMenu {
    private final Container container;
    @Nullable
    private final CannonBoatEntity boat;

    /** Server-side (the boat is never null here). */
    public CannonBoatMenu(int id, Inventory inv, @Nullable CannonBoatEntity boat) {
        this(id, inv, boat, boat != null ? boat : new SimpleContainer(2));
    }

    /** Client menu factory (IContainerFactory), CannonBoatRegistry.MENU. */
    public CannonBoatMenu(int id, Inventory inv, FriendlyByteBuf buf) {
        this(id, inv, lookup(inv, buf.readVarInt()));
    }

    @Nullable
    private static CannonBoatEntity lookup(Inventory inv, int entityId) {
        return inv.player.level().getEntity(entityId) instanceof CannonBoatEntity b ? b : null;
    }

    private CannonBoatMenu(int id, Inventory inv, @Nullable CannonBoatEntity boat, Container container) {
        super(CannonBoatRegistry.MENU.get(), id);
        this.boat = boat;
        this.container = container;
        checkContainerSize(container, 2);
        container.startOpen(inv.player);

        this.addSlot(new DelegatingSlot(container, 0, 38, 35, this));
        this.addSlot(new DelegatingSlot(container, 1, 85, 35, this));

        for (int si = 0; si < 3; ++si) {
            for (int sj = 0; sj < 9; ++sj) {
                this.addSlot(new Slot(inv, sj + (si + 1) * 9, 8 + sj * 18, 84 + si * 18));
            }
        }
        for (int si = 0; si < 9; ++si) {
            this.addSlot(new Slot(inv, si, 8 + si * 18, 142));
        }
    }

    @Nullable
    public CannonBoatEntity getBoat() {
        return boat;
    }

    @Override
    public boolean stillValid(Player player) {
        return boat != null && boat.stillValid(player);
    }

    /** CannonContainerMenu.java:62-90. */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack itemCopy = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (slot.hasItem()) {
            ItemStack item = slot.getItem();
            itemCopy = item.copy();
            if (index < this.container.getContainerSize()) {
                if (!this.moveItemStackTo(item, this.container.getContainerSize(), this.slots.size(), true)) {
                    return ItemStack.EMPTY;
                }
            } else if (this.moveItemStackTo(item, 0, this.container.getContainerSize(), false)) {
                return ItemStack.EMPTY;
            }

            if (item.isEmpty()) {
                slot.setByPlayer(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }

            if (item.getCount() == itemCopy.getCount()) {
                return ItemStack.EMPTY;
            }

            slot.onTake(player, item);
        }
        return itemCopy;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        container.stopOpen(player);
    }
}
