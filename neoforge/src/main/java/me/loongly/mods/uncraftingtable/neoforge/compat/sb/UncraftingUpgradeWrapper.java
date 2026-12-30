package me.loongly.mods.uncraftingtable.neoforge.compat.sb;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.p3pp3rf1y.sophisticatedcore.api.IStorageWrapper;
import net.p3pp3rf1y.sophisticatedcore.init.ModCoreDataComponents;
import net.p3pp3rf1y.sophisticatedcore.inventory.StatefulComponentItemHandler;
import net.p3pp3rf1y.sophisticatedcore.upgrades.UpgradeWrapperBase;
import net.p3pp3rf1y.sophisticatedcore.util.InventoryHelper;

import java.util.function.Consumer;

public class UncraftingUpgradeWrapper extends UpgradeWrapperBase<UncraftingUpgradeWrapper, UncraftingUpgradeItem> {

    private final StatefulComponentItemHandler inventory;

    protected UncraftingUpgradeWrapper(IStorageWrapper storageWrapper, ItemStack upgrade, Consumer<ItemStack> upgradeSaveHandler) {
        super(storageWrapper, upgrade, upgradeSaveHandler);
        if (upgrade.has(DataComponents.CONTAINER)) {
            upgrade.set(ModCoreDataComponents.LENIENT_CONTAINER, upgrade.get(DataComponents.CONTAINER));
        }
        upgrade.remove(DataComponents.CONTAINER);

        inventory = new StatefulComponentItemHandler(upgrade, ModCoreDataComponents.LENIENT_CONTAINER.get(), 1) {
            @Override
            protected void onContentsChanged(int slot, ItemStack oldStack, ItemStack newStack) {
                super.onContentsChanged(slot, oldStack, newStack);
                save();
            }

            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return true;
            }
        };
    }

    public StatefulComponentItemHandler getInventory() {
        return inventory;
    }

    @Override
    public boolean canBeDisabled() {
        return false;
    }

    public boolean shouldShiftClickIntoStorage() {
        return upgrade.getOrDefault(ModCoreDataComponents.SHIFT_CLICK_INTO_STORAGE, true);
    }

    public void setShiftClickIntoStorage(boolean shiftClickIntoStorage) {
        upgrade.set(ModCoreDataComponents.SHIFT_CLICK_INTO_STORAGE, shiftClickIntoStorage);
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
