package me.loongly.mods.uncraftingtable.common.menu;

import me.loongly.mods.uncraftingtable.common.UncraftingRecipe;
import me.loongly.mods.uncraftingtable.common.UncraftingTable;
import me.loongly.mods.uncraftingtable.common.block.UncraftingTableBlock;
import me.loongly.mods.uncraftingtable.common.block.UncraftingTableBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.List;

public class UncraftingTableMenu extends AbstractContainerMenu {

    private final UncraftingTableBlockEntity blockEntity;
    private final Player player;
    private List<UncraftingRecipe> recipes = List.of();

    public UncraftingTableMenu(int containerId, Inventory playerInventory, UncraftingTableBlockEntity blockEntity) {
        super(UncraftingTable.MENU_TYPE.get(), containerId);
        this.blockEntity = blockEntity;
        this.player = playerInventory.player;

        Container input = blockEntity.getInputContainer();
        addSlot(new Slot(input, 0, 35, 34, Slot.Section.INPUT));
        addStandardInventorySlots(playerInventory, 8, 83);
    }

    public UncraftingTableBlockEntity getBlockEntity() {
        return blockEntity;
    }

    /** Client-side: the recipe list last received from the server. */
    public List<UncraftingRecipe> getRecipes() {
        return recipes;
    }

    /** Client-side: stores the recipe list received from the server. */
    public void receiveRecipes(List<UncraftingRecipe> recipes) {
        this.recipes = recipes;
    }

    /** Server-side: recomputes the recipe list for the current input and sends it to the client. */
    public void refreshRecipes() {
        if (player.level().isClientSide()) {
            return;
        }
        ItemStack input = blockEntity.getInputContainer().getItem(0);
        this.recipes = UncraftingRecipe.find(player.level(), input);
        UncraftingTable.SEND_RECIPES.accept(player, this.recipes);
    }

    /** Client-side factory: reads the block position written by the server and finds the block entity. */
    public static UncraftingTableMenu fromBuffer(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf buffer) {
        BlockPos pos = buffer.readBlockPos();
        Level level = playerInventory.player.level();
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (blockEntity instanceof UncraftingTableBlockEntity uncraftingTableBlockEntity) {
            return new UncraftingTableMenu(containerId, playerInventory, uncraftingTableBlockEntity);
        }
        throw new IllegalStateException("Uncrafting table block entity not found at " + pos);
    }

    /**
     * Authoritative uncraft action. Called from the server after the client sent the
     * selected recipe id (equivalent of the LeviLamina {@code take_output} action).
     */
    public void uncraft(String recipeId) {
        if (player.level().isClientSide()) {
            return;
        }
        ItemStack input = blockEntity.getInputContainer().getItem(0);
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
        if (recipe == null) {
            return;
        }

        int inputCount = input.getCount();
        if (inputCount < recipe.resultCount()) {
            return;
        }

        int remaining = inputCount - recipe.resultCount();
        if (remaining <= 0) {
            blockEntity.getInputContainer().setItem(0, ItemStack.EMPTY);
        } else {
            input.shrink(recipe.resultCount());
        }
        blockEntity.getInputContainer().setChanged();

        for (UncraftingRecipe.IngredientView ingredient : recipe.grid()) {
            if (ingredient.isEmpty()) {
                continue;
            }
            addToPlayer(ingredient.type(), ingredient.count());
        }
    }

    private void addToPlayer(String type, int count) {
        if (count <= 0 || type == null || type.isEmpty()) {
            return;
        }
        var key = net.minecraft.resources.Identifier.tryParse(type);
        if (key == null) {
            return;
        }
        var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(key);
        if (item == net.minecraft.world.item.Items.AIR) {
            return;
        }
        ItemStack stack = new ItemStack(item, count);
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false, net.minecraft.util.Prediction.SERVER_ONLY);
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (slot.hasItem()) {
            ItemStack stack = slot.getItem();
            result = stack.copy();
            if (index == 0) {
                if (!this.moveItemStackTo(stack, 1, 37, true)) {
                    return ItemStack.EMPTY;
                }
            } else if (!this.moveItemStackTo(stack, 0, 1, false)) {
                return ItemStack.EMPTY;
            }
            if (stack.isEmpty()) {
                slot.set(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
            if (stack.getCount() == result.getCount()) {
                return ItemStack.EMPTY;
            }
            slot.onTake(player, stack);
        }
        return result;
    }

    @Override
    public boolean stillValid(Player player) {
        if (blockEntity.getLevel() == null) {
            return false;
        }
        BlockPos pos = blockEntity.getBlockPos();
        return blockEntity.getLevel().getBlockState(pos).getBlock() instanceof UncraftingTableBlock;
    }
}
