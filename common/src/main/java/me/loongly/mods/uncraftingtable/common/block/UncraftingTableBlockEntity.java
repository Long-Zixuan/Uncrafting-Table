package me.loongly.mods.uncraftingtable.common.block;

import me.loongly.mods.uncraftingtable.common.UncraftingTable;
import me.loongly.mods.uncraftingtable.common.menu.UncraftingTableMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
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
    public void writeClientSideData(AbstractContainerMenu menu, RegistryFriendlyByteBuf buffer) {
        buffer.writeBlockPos(this.getBlockPos());
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        ContainerHelper.saveAllItems(output, inputContainer.getItems());
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        ContainerHelper.loadAllItems(input, inputContainer.getItems());
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if (this.level != null) {
            Containers.dropContents(this.level, pos, inputContainer);
        }
        super.preRemoveSideEffects(pos, state);
    }
}
