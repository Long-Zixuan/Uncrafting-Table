package me.loongly.mods.uncraftingtable.neoforge.compat.sb;

import me.loongly.mods.uncraftingtable.common.UncraftingRecipe;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.p3pp3rf1y.sophisticatedcore.common.gui.SlotSuppliedHandler;
import net.p3pp3rf1y.sophisticatedcore.common.gui.UpgradeContainerBase;
import net.p3pp3rf1y.sophisticatedcore.common.gui.UpgradeContainerType;
import net.p3pp3rf1y.sophisticatedcore.util.NBTHelper;

import java.util.List;

public class UncraftingUpgradeContainer extends UpgradeContainerBase<UncraftingUpgradeWrapper, UncraftingUpgradeContainer> {

    public static final UpgradeContainerType<UncraftingUpgradeWrapper, UncraftingUpgradeContainer> TYPE =
            new UpgradeContainerType<>(UncraftingUpgradeContainer::new);

    private static final String DATA_UNCRACT = "uncraft";
    private static final String DATA_SHIFT_CLICK_INTO_STORAGE = "shiftClickIntoStorage";

    public UncraftingUpgradeContainer(Player player, int upgradeContainerId, UncraftingUpgradeWrapper upgradeWrapper,
            UpgradeContainerType<UncraftingUpgradeWrapper, UncraftingUpgradeContainer> type) {
        super(player, upgradeContainerId, upgradeWrapper, type);
        slots.add(new SlotSuppliedHandler(() -> upgradeWrapper.getInventory(), 0, 0, 0));
    }

    /** Client -> server: request an uncraft of the given recipe id. */
    public void requestUncraft(String recipeId) {
        if (recipeId == null || recipeId.isEmpty()) {
            return;
        }
        sendDataToServer(() -> NBTHelper.putString(new CompoundTag(), DATA_UNCRACT, recipeId));
    }

    @Override
    public void handlePacket(CompoundTag data) {
        if (data.contains(DATA_UNCRACT)) {
            doUncraft(data.getString(DATA_UNCRACT));
        }
        if (data.contains(DATA_SHIFT_CLICK_INTO_STORAGE)) {
            setShiftClickIntoStorage(data.getBoolean(DATA_SHIFT_CLICK_INTO_STORAGE));
        }
    }

    public boolean shouldShiftClickIntoStorage() {
        return upgradeWrapper.shouldShiftClickIntoStorage();
    }

    public void setShiftClickIntoStorage(boolean shiftClickIntoStorage) {
        upgradeWrapper.setShiftClickIntoStorage(shiftClickIntoStorage);
        sendDataToServer(() -> NBTHelper.putBoolean(new CompoundTag(), DATA_SHIFT_CLICK_INTO_STORAGE, shiftClickIntoStorage));
    }

    private void doUncraft(String recipeId) {
        if (player.level().isClientSide()) {
            return;
        }
        ItemStack input = upgradeWrapper.getInventory().getStackInSlot(0);
        if (input.isEmpty()) {
            return;
        }

        List<UncraftingRecipe> recipes = UncraftingRecipe.find(player.level(), input);
        UncraftingRecipe recipe = null;
        for (UncraftingRecipe candidate : recipes) {
            if (candidate.recipeId().equals(recipeId)) {
                recipe = candidate;
                break;
            }
        }
        if (recipe == null || input.getCount() < recipe.resultCount()) {
            return;
        }

        int remaining = input.getCount() - recipe.resultCount();
        if (remaining <= 0) {
            upgradeWrapper.getInventory().setStackInSlot(0, ItemStack.EMPTY);
        } else {
            ItemStack updated = input.copy();
            updated.setCount(remaining);
            upgradeWrapper.getInventory().setStackInSlot(0, updated);
        }

        for (UncraftingRecipe.IngredientView ingredient : recipe.grid()) {
            giveIngredient(ingredient);
        }
    }

    private void giveIngredient(UncraftingRecipe.IngredientView ingredient) {
        if (ingredient.isEmpty()) {
            return;
        }
        ResourceLocation key = ResourceLocation.tryParse(ingredient.type());
        if (key == null) {
            return;
        }
        var item = BuiltInRegistries.ITEM.get(key);
        if (item == Items.AIR) {
            return;
        }
        ItemStack stack = new ItemStack(item, ingredient.count());
        upgradeWrapper.giveToStorageOrPlayer(player, stack);
    }
}
