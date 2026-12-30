package me.loongly.mods.uncraftingtable.neoforge.compat.sb;

import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.p3pp3rf1y.sophisticatedcore.api.IStorageWrapper;
import net.p3pp3rf1y.sophisticatedcore.init.ModCoreDataComponents;
import net.p3pp3rf1y.sophisticatedcore.inventory.ComponentItemStacksHandler;
import net.p3pp3rf1y.sophisticatedcore.upgrades.UpgradeWrapperBase;

import java.util.function.Consumer;

public class UncraftingUpgradeWrapper extends UpgradeWrapperBase<UncraftingUpgradeWrapper, UncraftingUpgradeItem> {

    private final ComponentItemStacksHandler inventory;

    protected UncraftingUpgradeWrapper(IStorageWrapper storageWrapper, ItemStack upgrade, Consumer<ItemStack> upgradeSaveHandler) {
        super(storageWrapper, upgrade, upgradeSaveHandler);
        if (upgrade.has(DataComponents.CONTAINER)) {
            upgrade.set(ModCoreDataComponents.LENIENT_CONTAINER, upgrade.get(DataComponents.CONTAINER));
        }
        upgrade.remove(DataComponents.CONTAINER);

        inventory = new ComponentItemStacksHandler(upgrade, ModCoreDataComponents.LENIENT_CONTAINER.get(), 1) {
            @Override
            protected void onContentsChanged(int slot, ItemStack newStack) {
                super.onContentsChanged(slot, newStack);
                save();
            }

            @Override
            public boolean isValid(int slot, ItemResource resource) {
                return true;
            }
        };
    }

    public ComponentItemStacksHandler getInventory() {
        return inventory;
    }

    public ItemStack getInputStack() {
        return inventory.getStackInSlot(0);
    }

    public void setInputStack(ItemStack stack) {
        inventory.set(0, ItemResource.of(stack), stack.getCount());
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
            ItemResource resource = ItemResource.of(stack);
            try (Transaction tx = Transaction.openRoot()) {
                int inserted = storageWrapper.getInventoryHandler().insert(resource, stack.getCount(), tx);
                tx.commit();
                stack.shrink(inserted);
                if (stack.isEmpty()) {
                    return;
                }
            }
        }
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false, net.minecraft.util.Prediction.SERVER_ONLY);
        }
    }
}
