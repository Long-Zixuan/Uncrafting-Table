package me.loongly.mods.uncraftingtable.forge.compat.sb;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.ItemStackHandler;
import net.p3pp3rf1y.sophisticatedcore.api.IStorageWrapper;
import net.p3pp3rf1y.sophisticatedcore.upgrades.UpgradeWrapperBase;
import net.p3pp3rf1y.sophisticatedcore.util.InventoryHelper;

import java.util.function.Consumer;

public class UncraftingUpgradeWrapper extends UpgradeWrapperBase<UncraftingUpgradeWrapper, UncraftingUpgradeItem> {

    private static final String INVENTORY_TAG = "UncraftingInventory";
    private static final String STORAGE_TAG = "UncraftingShiftClickIntoStorage";

    private final ItemStackHandler inventory;

    protected UncraftingUpgradeWrapper(IStorageWrapper storageWrapper, ItemStack upgrade, Consumer<ItemStack> upgradeSaveHandler) {
        super(storageWrapper, upgrade, upgradeSaveHandler);
        inventory = new ItemStackHandler(1) {
            @Override
            protected void onContentsChanged(int slot) {
                saveInventory();
            }

            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return true;
            }
        };
        CompoundTag tag = upgrade.getTag();
        if (tag != null && tag.contains(INVENTORY_TAG)) {
            inventory.deserializeNBT(tag.getCompound(INVENTORY_TAG));
        }
    }

    private void saveInventory() {
        upgrade.getOrCreateTag().put(INVENTORY_TAG, inventory.serializeNBT());
        save();
    }

    public ItemStackHandler getInventory() {
        return inventory;
    }

    @Override
    public boolean canBeDisabled() {
        return false;
    }

    public boolean shouldShiftClickIntoStorage() {
        CompoundTag tag = upgrade.getTag();
        return tag == null || !tag.contains(STORAGE_TAG) || tag.getBoolean(STORAGE_TAG);
    }

    public void setShiftClickIntoStorage(boolean shiftClickIntoStorage) {
        upgrade.getOrCreateTag().putBoolean(STORAGE_TAG, shiftClickIntoStorage);
        save();
    }

    /**
     * Sends an uncrafted ingredient either into the backpack storage (toggle on) or into
     * the player's inventory. Anything that does not fit is dropped.
     */
    public void giveToStorageOrPlayer(Player player, ItemStack stack) {
        if (shouldShiftClickIntoStorage()) {
            stack = InventoryHelper.insertIntoInventory(stack, storageWrapper.getInventoryHandler(), false);
            if (stack.isEmpty()) {
                return;
            }
        }
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }
}