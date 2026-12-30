package me.loongly.mods.uncraftingtable.neoforge.compat.sb;

import me.loongly.mods.uncraftingtable.common.UncraftingRecipe;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;
import net.p3pp3rf1y.sophisticatedcore.common.gui.SlotSuppliedHandler;
import net.p3pp3rf1y.sophisticatedcore.common.gui.UpgradeContainerBase;
import net.p3pp3rf1y.sophisticatedcore.common.gui.UpgradeContainerType;
import net.p3pp3rf1y.sophisticatedcore.util.NBTHelper;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class UncraftingUpgradeContainer extends UpgradeContainerBase<UncraftingUpgradeWrapper, UncraftingUpgradeContainer> {

    public static final UpgradeContainerType<UncraftingUpgradeWrapper, UncraftingUpgradeContainer> TYPE =
            new UpgradeContainerType<>(UncraftingUpgradeContainer::new);

    /** Client-side open containers, keyed by upgrade container id, for routing the recipe sync. */
    public static final Map<Integer, UncraftingUpgradeContainer> CLIENT_CONTAINERS = new HashMap<>();

    private static final String DATA_UNCRACT = "uncraft";
    private static final String DATA_REQUEST_RECIPES = "requestRecipes";

    private List<UncraftingRecipe> recipes = List.of();
    private static final String DATA_SHIFT_CLICK_INTO_STORAGE = "shiftClickIntoStorage";

    public UncraftingUpgradeContainer(Player player, int upgradeContainerId, UncraftingUpgradeWrapper upgradeWrapper,
            UpgradeContainerType<UncraftingUpgradeWrapper, UncraftingUpgradeContainer> type) {
        super(player, upgradeContainerId, upgradeWrapper, type);
        slots.add(new SlotSuppliedHandler(() -> upgradeWrapper.getInventory(), 0, 0, 0));
        if (player.level().isClientSide()) {
            CLIENT_CONTAINERS.put(upgradeContainerId, this);
        }
    }

    /** Client -> server: request the recipe list for the current input. */
    public void requestRecipes() {
        sendDataToServer(() -> NBTHelper.putBoolean(new CompoundTag(), DATA_REQUEST_RECIPES, true));
    }

    /** Client-side: the recipe list last received from the server. */
    public List<UncraftingRecipe> getRecipes() {
        return recipes;
    }

    /** Client-side: stores the recipe list received from the server. */
    public void receiveRecipes(List<UncraftingRecipe> recipes) {
        this.recipes = recipes;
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
        if (data.contains(DATA_REQUEST_RECIPES)) {
            refreshRecipes();
        }
    }

    /** Server-side: recomputes the recipe list for the current input and sends it to the client. */
    private void refreshRecipes() {
        if (player.level().isClientSide()) {
            return;
        }
        ItemStack input = upgradeWrapper.getInventory().getStackInSlot(0);
        this.recipes = UncraftingRecipe.find(player.level(), input);
        if (player instanceof ServerPlayer serverPlayer) {
            PacketDistributor.sendToPlayer(serverPlayer,
                    new SyncUpgradeRecipesPayload(getUpgradeContainerId(), UncraftingRecipe.listToJson(this.recipes)));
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
        var item = BuiltInRegistries.ITEM.getValue(key);
        if (item == Items.AIR) {
            return;
        }
        ItemStack stack = new ItemStack(item, ingredient.count());
        upgradeWrapper.giveToStorageOrPlayer(player, stack);
    }
}
