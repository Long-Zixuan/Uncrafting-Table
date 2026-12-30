package me.loongly.mods.uncraftingtable.neoforge.compat.sb;

import me.loongly.mods.uncraftingtable.common.UncraftingRecipe;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.p3pp3rf1y.sophisticatedcore.client.gui.StorageScreenBase;
import net.p3pp3rf1y.sophisticatedcore.client.gui.UpgradeSettingsTab;
import net.p3pp3rf1y.sophisticatedcore.client.gui.controls.Button;
import net.p3pp3rf1y.sophisticatedcore.client.gui.controls.ButtonDefinition;
import net.p3pp3rf1y.sophisticatedcore.client.gui.controls.ButtonDefinitions;
import net.p3pp3rf1y.sophisticatedcore.client.gui.controls.ToggleButton;
import net.p3pp3rf1y.sophisticatedcore.client.gui.utils.Dimension;
import net.p3pp3rf1y.sophisticatedcore.client.gui.utils.GuiHelper;
import net.p3pp3rf1y.sophisticatedcore.client.gui.utils.Position;
import net.p3pp3rf1y.sophisticatedcore.client.gui.utils.TextureBlitData;
import net.p3pp3rf1y.sophisticatedcore.client.gui.utils.UV;

import java.util.List;
import java.util.Map;

public class UncraftingUpgradeTab extends UpgradeSettingsTab<UncraftingUpgradeContainer> {

    /** Right arrow used as the uncraft action button icon. */
    private static final TextureBlitData UNCRAFT_ARROW = new TextureBlitData(GuiHelper.GUI_CONTROLS, Dimension.SQUARE_256,
            new UV(56, 221), new Dimension(14, 15));
    /** The crafting upgrade tab's down arrow (input -> output). */
    private static final TextureBlitData CRAFTING_ARROW = new TextureBlitData(GuiHelper.GUI_CONTROLS,
            new UV(97, 216), new Dimension(15, 8));

    /** Same look as the crafting upgrade's toggle, but with uncrafting-specific tooltips. */
    private static final ButtonDefinition.Toggle<Boolean> OUTPUT_DESTINATION = ButtonDefinitions.createToggleButtonDefinition(Map.of(
            true, GuiHelper.getButtonStateData(new UV(32, 48), Dimension.SQUARE_16, new Position(1, 1),
                    Component.translatable("uncrafting.ui.output_to_backpack")),
            false, GuiHelper.getButtonStateData(new UV(48, 48), Dimension.SQUARE_16, new Position(1, 1),
                    Component.translatable("uncrafting.ui.output_to_inventory"))));

    // Narrow vertical layout like the crafting upgrade tab (relative to the tab's x, y).
    private static final int TAB_WIDTH = 63;
    private static final int TAB_HEIGHT = 152;
    private static final int INPUT_X = 23;
    private static final int INPUT_Y = 24;
    private static final int ARROW_X = 24;
    private static final int ARROW_Y = 44;
    private static final int OUTPUT_X = 4;
    private static final int OUTPUT_Y = 56;
    private static final int PREV_X = 4;
    private static final int PREV_Y = 112;
    private static final int NEXT_X = 45;
    private static final int NEXT_Y = 112;
    private static final int PAGE_BUTTON_SIZE = 14;
    private static final int UNCRAFT_BUTTON_X = 22;
    private static final int UNCRAFT_BUTTON_Y = 112;
    private static final int STATUS_X = 3;
    private static final int STATUS_Y = 132;
    private static final float STATUS_SCALE = 0.6f;

    private final Button uncraftButton;
    private int page;
    private List<UncraftingRecipe> recipes = List.of();
    private ItemStack lastInput = ItemStack.EMPTY;

    public UncraftingUpgradeTab(UncraftingUpgradeContainer container, Position position, StorageScreenBase<?> screen) {
        super(container, position, screen, Component.translatable("item.sophisticatedbackpacks.uncrafting_upgrade_ui_title"),
                Component.translatable("upgrade.uncrafting.summary"));
        openTabDimension = new Dimension(TAB_WIDTH, TAB_HEIGHT);

        uncraftButton = new Button(
                new Position(x + UNCRAFT_BUTTON_X, y + UNCRAFT_BUTTON_Y),
                new ButtonDefinition(Dimension.SQUARE_18, GuiHelper.DEFAULT_BUTTON_BACKGROUND, GuiHelper.DEFAULT_BUTTON_HOVERED_BACKGROUND,
                        UNCRAFT_ARROW, Component.translatable("upgrade.uncrafting.uncraft")),
                buttonId -> requestUncraftCurrent());
        addHideableChild(uncraftButton);

        // Same "where does the result go" toggle as the crafting upgrade tab:
        // backpack storage vs. the player's inventory.
        addHideableChild(new ToggleButton<>(
                new Position(x + 3, y + 24),
                OUTPUT_DESTINATION,
                buttonId -> getContainer().setShiftClickIntoStorage(!getContainer().shouldShiftClickIntoStorage()),
                getContainer()::shouldShiftClickIntoStorage));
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
        ItemStack input = getContainer().getSlots().get(0).getItem();
        if (!ItemStack.isSameItemSameComponents(input, lastInput)) {
            lastInput = input.copy();
            page = 0;
            getContainer().requestRecipes();
        }
        recipes = getContainer().getRecipes();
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
    protected void extractBg(GuiGraphicsExtractor graphics, Minecraft minecraft, int mouseX, int mouseY) {
        super.extractBg(graphics, minecraft, mouseX, mouseY);
        if (getContainer().isOpen()) {
            Slot inputSlot = getContainer().getSlots().get(0);
            GuiHelper.renderSlotsBackground(graphics,
                    inputSlot.x + screen.getGuiLeft() - 1,
                    inputSlot.y + screen.getGuiTop() - 1, 1, 1);
            GuiHelper.blit(graphics, x + ARROW_X, y + ARROW_Y, CRAFTING_ARROW);
            GuiHelper.renderSlotsBackground(graphics, x + OUTPUT_X - 1, y + OUTPUT_Y - 1, 3, 3);
        }
    }

    @Override
    protected void extractWidget(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTicks) {
        super.extractWidget(graphics, mouseX, mouseY, partialTicks);
        if (!isOpen) {
            return;
        }
        refreshRecipes();

        UncraftingRecipe recipe = currentRecipe();
        if (recipe != null) {
            renderIngredients(graphics, recipe);
            if (recipes.size() > 1) {
                graphics.text(font, "<", x + PREV_X + 4, y + PREV_Y + 3, 0xFF4C4C4C, false);
                graphics.text(font, ">", x + NEXT_X + 4, y + NEXT_Y + 3, 0xFF4C4C4C, false);
            }
        }

        renderStatus(graphics);
    }

    private void renderStatus(GuiGraphicsExtractor graphics) {
        Component status = statusText();
        int maxWidth = (int) (TAB_WIDTH / STATUS_SCALE);
        List<FormattedCharSequence> lines = font.split(status, maxWidth);
        graphics.pose().pushMatrix();
        graphics.pose().translate(x + STATUS_X, y + STATUS_Y);
        graphics.pose().scale(STATUS_SCALE, STATUS_SCALE);
        int lineHeight = font.lineHeight + 1;
        int yy = 0;
        for (FormattedCharSequence line : lines) {
            graphics.text(font, line, 0, yy, 0xFF4C4C4C, false);
            yy += lineHeight;
        }
        graphics.pose().popMatrix();
    }

    private Component statusText() {
        ItemStack input = getContainer().getSlots().get(0).getItem();
        if (input.isEmpty()) {
            return Component.translatable("uncrafting.ui.empty_hint");
        }
        if (UncraftingRecipe.isDamaged(input)) {
            return Component.translatable("uncrafting.ui.damaged");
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
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();
        if (isOpen && event.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT) {
            if (recipes.size() > 1) {
                if (isOverRect(mouseX, mouseY, PREV_X, PREV_Y, PAGE_BUTTON_SIZE)) {
                    page = (page - 1 + recipes.size()) % recipes.size();
                    return true;
                }
                if (isOverRect(mouseX, mouseY, NEXT_X, NEXT_Y, PAGE_BUTTON_SIZE)) {
                    page = (page + 1) % recipes.size();
                    return true;
                }
            }
            UncraftingRecipe recipe = currentRecipe();
            if (recipe != null) {
                for (int i = 0; i < 9; i++) {
                    if (recipe.grid().get(i).isEmpty()) {
                        continue;
                    }
                    int col = i % 3;
                    int row = i / 3;
                    if (isOverRect(mouseX, mouseY, OUTPUT_X + col * 18, OUTPUT_Y + row * 18, 16)) {
                        requestUncraftCurrent();
                        return true;
                    }
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    private boolean isOverRect(double mouseX, double mouseY, int rx, int ry, int size) {
        return mouseX >= x + rx && mouseX < x + rx + size
                && mouseY >= y + ry && mouseY < y + ry + size;
    }

    private void renderIngredients(GuiGraphicsExtractor graphics, UncraftingRecipe recipe) {
        for (int i = 0; i < 9; i++) {
            UncraftingRecipe.IngredientView ingredient = recipe.grid().get(i);
            if (ingredient.isEmpty()) {
                continue;
            }
            Identifier key = Identifier.tryParse(ingredient.type());
            if (key == null) {
                continue;
            }
            var item = BuiltInRegistries.ITEM.getValue(key);
            if (item == Items.AIR) {
                continue;
            }
            int col = i % 3;
            int row = i / 3;
            ItemStack stack = new ItemStack(item, ingredient.count());
            GuiHelper.renderItemInGUI(graphics, minecraft, stack, x + OUTPUT_X + col * 18, y + OUTPUT_Y + row * 18, true);
        }
    }
}
