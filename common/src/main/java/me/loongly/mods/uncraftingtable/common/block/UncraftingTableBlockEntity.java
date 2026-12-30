package me.loongly.mods.uncraftingtable.common.block;

import me.loongly.mods.uncraftingtable.common.UncraftingTable;
import me.loongly.mods.uncraftingtable.common.menu.UncraftingTableMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public class UncraftingTableBlockEntity extends BlockEntity implements MenuProvider {

    private final SimpleContainer inputContainer = new SimpleContainer(1) {
        @Override
        public void setChanged() {
            super.setChanged();
            UncraftingTableBlockEntity.this.setChanged();
        }
    };

    public UncraftingTableBlockEntity(BlockPos pos, BlockState state) {
        super(UncraftingTable.BLOCK_ENTITY_TYPE.get(), pos, state);
    }

    public SimpleContainer getInputContainer() {
        return inputContainer;
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("container.uncrafting_table");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new UncraftingTableMenu(containerId, playerInventory, this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("Input", inputContainer.createTag(registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("Input", 9)) {
            inputContainer.fromTag(tag.getList("Input", 10), registries);
        }
    }
}
