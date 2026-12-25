package me.loongly.mods.uncraftingtable.neoforge.compat.sb;

import me.loongly.mods.uncraftingtable.common.UncraftingRecipe;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.p3pp3rf1y.sophisticatedcore.client.gui.StorageScreenBase;
import net.p3pp3rf1y.sophisticatedcore.client.gui.UpgradeSettingsTab;
import net.p3pp3rf1y.sophisticatedcore.client.gui.controls.Button;
import net.p3pp3rf1y.sophisticatedcore.client.gui.controls.ButtonDefinition;
import net.p3pp3rf1y.sophisticatedcore.client.gui.utils.Dimension;
import net.p3pp3rf1y.sophisticatedcore.client.gui.utils.GuiHelper;
import net.p3pp3rf1y.sophisticatedcore.client.gui.utils.Position;
import net.p3pp3rf1y.sophisticatedcore.client.gui.utils.TextureBlitData;
import net.p3pp3rf1y.sophisticatedcore.client.gui.utils.UV;

import java.util.List;

public class UncraftingUpgradeTab extends UpgradeSettingsTab<UncraftingUpgradeContainer> {

    private static final TextureBlitData UNCRAFT_ARROW = new TextureBlitData(GuiHelper.GUI_CONTROLS, Dimension.SQUARE_256,
            new UV(56, 221), new Dimension(14, 15));

    // Layout relative to the tab's (x, y).
    private static final int INPUT_X = 4;
    private static final int INPUT_Y = 24;
    private static final int OUTPUT_X = 44;
    private static final int OUTPUT_Y = 8;
    private static final int PREV_X = 44;
    private static final int PREV_Y = 66;
    private static final int NEXT_X = 82;
    private static final int NEXT_Y = 66;
    private static final int PAGE_BUTTON_SIZE = 14;
    private static final float STATUS_SCALE = 0.7f;

    private final Button uncraftButton;
    private int page;
    private List<UncraftingRecipe> recipes = List.of();
    private ItemStack lastInput = ItemStack.EMPTY;

    public UncraftingUpgradeTab(UncraftingUpgradeContainer container, Position position, StorageScreenBase<?> screen) {
        super(container, position, screen, Component.translatable("item.sophisticatedbackpacks.uncrafting_upgrade_ui_title"),
                Component.translatable("upgrade.uncrafting.summary"));
        openTabDimension = new Dimension(150, 110);

        uncraftButton = new Button(
                new Position(x + 104, y + INPUT_Y),
                new ButtonDefinition(Dimension.SQUARE_18, GuiHelper.DEFAULT_BUTTON_BACKGROUND, GuiHelper.DEFAULT_BUTTON_HOVERED_BACKGROUND,
                        UNCRAFT_ARROW, Component.translatable("upgrade.uncrafting.uncraft")),
                buttonId -> requestUncraftCurrent());
        addHideableChild(uncraftButton);
    }

    private void requestUncraftCurrent() {
        UncraftingRecipe recipe = currentRecipe();
        if (recipe != null) {
            getContainer().requestUncraft(recipe.recipeId());
        }
    }

    @Override
    public void tick() {
        super.tick();
        refreshRecipes();
    }

    private void refreshRecipes() {
        if (minecraft == null || minecraft.level == null) {
            recipes = List.of();
            lastInput = ItemStack.EMPTY;
            return;
        }
        ItemStack input = getContainer().getSlots().get(0).getItem();
        if (!ItemStack.isSameItemSameComponents(input, lastInput)) {
            lastInput = input.copy();
            page = 0;
            recipes = input.isEmpty() ? List.of() : UncraftingRecipe.find(minecraft.level, input);
        }
        if (page < 0 || page >= recipes.size()) {
            page = 0;
        }
    }

    private UncraftingRecipe currentRecipe() {
        if (recipes.isEmpty() || page < 0 || page >= recipes.size()) {
            return null;
        }
        return recipes.get(page);
    }

    @Override
    protected void moveSlotsToTab() {
        Slot inputSlot = getContainer().getSlots().get(0);
        inputSlot.x = x - screen.getGuiLeft() + INPUT_X;
        inputSlot.y = y + INPUT_Y - screen.getGuiTop();
    }

    @Override
    protected void renderBg(GuiGraphics guiGraphics, Minecraft minecraft, int mouseX, int mouseY) {
        super.renderBg(guiGraphics, minecraft, mouseX, mouseY);
        if (getContainer().isOpen()) {
            Slot inputSlot = getContainer().getSlots().get(0);
            GuiHelper.renderSlotsBackground(guiGraphics,
                    inputSlot.x + screen.getGuiLeft() - 1,
                    inputSlot.y + screen.getGuiTop() - 1, 1, 1);
            // 3x3 output grid background (only meaningful once a recipe is selected, harmless otherwise).
            GuiHelper.renderSlotsBackground(guiGraphics, x + OUTPUT_X - 1, y + OUTPUT_Y - 1, 3, 3);
        }
    }

    @Override
    protected void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTicks) {
        super.renderWidget(guiGraphics, mouseX, mouseY, partialTicks);
        if (!isOpen) {
            return;
        }
        refreshRecipes();

        UncraftingRecipe recipe = currentRecipe();
        if (recipe != null) {
            renderIngredients(guiGraphics, recipe);
            if (recipes.size() > 1) {
                guiGraphics.drawString(font, "<", x + PREV_X + 4, y + PREV_Y + 3, 0x4C4C4C, false);
                guiGraphics.drawString(font, ">", x + NEXT_X + 4, y + NEXT_Y + 3, 0x4C4C4C, false);
            }
        }

        renderStatus(guiGraphics);
    }

    private void renderStatus(GuiGraphics guiGraphics) {
        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(x + 4, y + 90, 0);
        guiGraphics.pose().scale(STATUS_SCALE, STATUS_SCALE, 1.0f);
        guiGraphics.drawString(font, statusText(), 0, 0, 0x4C4C4C, false);
        guiGraphics.pose().popPose();
    }

    private Component statusText() {
        ItemStack input = getContainer().getSlots().get(0).getItem();
        if (input.isEmpty()) {
            return Component.translatable("uncrafting.ui.empty_hint");
        }
        if (recipes.isEmpty()) {
            return Component.translatable("uncrafting.ui.no_recipe");
        }
        UncraftingRecipe recipe = currentRecipe();
        if (recipe == null) {
            return Component.translatable("uncrafting.ui.no_recipe");
        }
        int inputCount = input.getCount();
        if (inputCount < recipe.resultCount()) {
            return Component.translatable("uncrafting.ui.need_more", page + 1, recipes.size(), recipe.resultCount(), inputCount);
        }
        return Component.translatable("uncrafting.ui.can_uncraft", page + 1, recipes.size(), inputCount / recipe.resultCount());
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (isOpen && button == 0 && recipes.size() > 1) {
            if (isOverRect(mouseX, mouseY, PREV_X, PREV_Y)) {
                page = (page - 1 + recipes.size()) % recipes.size();
                return true;
            }
            if (isOverRect(mouseX, mouseY, NEXT_X, NEXT_Y)) {
                page = (page + 1) % recipes.size();
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private boolean isOverRect(double mouseX, double mouseY, int rx, int ry) {
        return mouseX >= x + rx && mouseX < x + rx + PAGE_BUTTON_SIZE
                && mouseY >= y + ry && mouseY < y + ry + PAGE_BUTTON_SIZE;
    }

    private void renderIngredients(GuiGraphics guiGraphics, UncraftingRecipe recipe) {
        for (int i = 0; i < 9; i++) {
            UncraftingRecipe.IngredientView ingredient = recipe.grid().get(i);
            if (ingredient.isEmpty()) {
                continue;
            }
            ResourceLocation key = ResourceLocation.tryParse(ingredient.type());
            if (key == null) {
                continue;
            }
            var item = BuiltInRegistries.ITEM.get(key);
            if (item == Items.AIR) {
                continue;
            }
            int col = i % 3;
            int row = i / 3;
            ItemStack stack = new ItemStack(item, ingredient.count());
            GuiHelper.renderItemInGUI(guiGraphics, minecraft, stack, x + OUTPUT_X + col * 18, y + OUTPUT_Y + row * 18, true);
        }
    }
}
