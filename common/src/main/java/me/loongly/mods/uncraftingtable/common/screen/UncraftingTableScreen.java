package me.loongly.mods.uncraftingtable.common.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import me.loongly.mods.uncraftingtable.common.ClientRecipeCache;
import me.loongly.mods.uncraftingtable.common.UncraftingRecipe;
import me.loongly.mods.uncraftingtable.common.UncraftingTable;
import me.loongly.mods.uncraftingtable.common.menu.UncraftingTableMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

import java.time.LocalDate;
import java.util.List;

public class UncraftingTableScreen extends AbstractContainerScreen<UncraftingTableMenu> {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(UncraftingTable.MOD_ID, "textures/gui/uncrafting_table.png");
    private static final int IMAGE_WIDTH = 175;
    private static final int IMAGE_HEIGHT = 164;

    // Layout (matching the LeviLamina native UI, in image space).
    private static final int INPUT_X = 35;
    private static final int INPUT_Y = 34;
    private static final int OUTPUT_X = 104;
    private static final int OUTPUT_Y = 16;
    private static final int PREV_X = 104;
    private static final int PREV_Y = 70;
    private static final int NEXT_X = 140;
    private static final int NEXT_Y = 70;
    private static final int BUTTON_SIZE = 15;

    // 4 月 4 日生日彩蛋按钮。
    private static final int BIRTHDAY_BUTTON_HEIGHT = 14;
    private static final String[] BIRTHDAY_LINKS = {
            "https://www.loongly.me/html/clock.html",
            "https://www.loongly.me/html/lain.html"
    };

    private int page;
    private List<UncraftingRecipe> recipes = List.of();
    private ItemStack lastInput = ItemStack.EMPTY;

    public UncraftingTableScreen(UncraftingTableMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = IMAGE_WIDTH;
        this.imageHeight = IMAGE_HEIGHT;
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        ItemStack input = this.menu.getSlot(0).getItem();
        if (!ItemStack.isSameItemSameComponents(input, this.lastInput)) {
            this.lastInput = input.copy();
            this.page = 0;
        }
        // 1.21.4+: 客户端没有完整配方表，配方由服务端下发（ClientRecipeCache）。
        List<UncraftingRecipe> cache = input.isEmpty() ? List.of() : ClientRecipeCache.get();
        if (!cache.equals(this.recipes)) {
            this.recipes = cache;
            if (this.page >= this.recipes.size()) {
                this.page = 0;
            }
        }
    }

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        // NeoForge 1.21.1: renderBg runs inside renderBackground BEFORE the
        // leftPos/topPos translate, so it must use absolute screen coordinates.
        RenderSystem.setShaderTexture(0, TEXTURE);
        guiGraphics.blit(RenderType::guiTextured, TEXTURE, this.leftPos, this.topPos, 0f, 0f, this.imageWidth, this.imageHeight, this.imageWidth, this.imageHeight);

        UncraftingRecipe current = currentRecipe();
        if (current != null) {
            for (int i = 0; i < 9; i++) {
                UncraftingRecipe.IngredientView ingredient = current.grid().get(i);
                if (ingredient.isEmpty()) {
                    continue;
                }
                int col = i % 3;
                int row = i / 3;
                ItemStack stack = stackOf(ingredient);
                if (stack.isEmpty()) {
                    continue;
                }
                int x = this.leftPos + OUTPUT_X + col * 18;
                int y = this.topPos + OUTPUT_Y + row * 18;
                guiGraphics.renderItem(stack, x, y);
                guiGraphics.renderItemDecorations(this.font, stack, x, y);
            }
        }
    }

    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        guiGraphics.drawString(this.font, Component.translatable("uncrafting.ui.title"), 8, 4, 0x4C4C4C, false);
        guiGraphics.drawString(this.font, statusText(), 8, 71, 0x4C4C4C, false);

        if (this.recipes.size() > 1) {
            guiGraphics.drawString(this.font, "<", PREV_X + 4, PREV_Y + 2, 0x4C4C4C, false);
            guiGraphics.drawString(this.font, ">", NEXT_X + 4, NEXT_Y + 2, 0x4C4C4C, false);
        }

        if (isBirthday()) {
            renderBirthdayButton(guiGraphics);
        }
    }

    private static boolean isBirthday() {
        LocalDate today = LocalDate.now();
        return today.getMonthValue() == 4 && today.getDayOfMonth() == 4;
    }

    private static String birthdayLabel() {
        return "🎂:" + (LocalDate.now().getYear() - 2004);
    }

    private int birthdayButtonWidth() {
        return this.font.width(birthdayLabel()) + 8;
    }

    private int birthdayButtonX() {
        return this.imageWidth - birthdayButtonWidth() - 1;
    }

    private int birthdayButtonY() {
        return this.imageHeight + 2;
    }

    private void renderBirthdayButton(GuiGraphics guiGraphics) {
        String label = birthdayLabel();
        int x = birthdayButtonX();
        int y = birthdayButtonY();
        int w = birthdayButtonWidth();
        int h = BIRTHDAY_BUTTON_HEIGHT;
        guiGraphics.fill(x, y, x + w, y + h, 0xCC3A2A2A);
        guiGraphics.fill(x, y, x + w, y + 1, 0xFFE38BA8);
        guiGraphics.fill(x, y + h - 1, x + w, y + h, 0xFFE38BA8);
        guiGraphics.fill(x, y, x + 1, y + h, 0xFFE38BA8);
        guiGraphics.fill(x + w - 1, y, x + w, y + h, 0xFFE38BA8);
        guiGraphics.drawString(this.font, label, x + 4, y + 3, 0xFFFFE0E8, false);
    }

    private static void openBirthdayLinks() {
        var platform = net.minecraft.Util.getPlatform();
        for (String link : BIRTHDAY_LINKS) {
            platform.openUri(link);
        }
    }

    private Component statusText() {
        ItemStack input = this.menu.getSlot(0).getItem();
        if (input.isEmpty()) {
            return Component.translatable("uncrafting.ui.empty_hint");
        }
        if (UncraftingRecipe.isDamaged(input)) {
            return Component.translatable("uncrafting.ui.damaged");
        }
        if (this.recipes.isEmpty()) {
            return Component.translatable("uncrafting.ui.no_recipe");
        }
        UncraftingRecipe current = currentRecipe();
        if (current == null) {
            return Component.translatable("uncrafting.ui.no_recipe");
        }
        int inputCount = input.getCount();
        if (inputCount < current.resultCount()) {
            return Component.translatable("uncrafting.ui.need_more", this.page + 1, this.recipes.size(),
                    current.resultCount(), inputCount);
        }
        return Component.translatable("uncrafting.ui.can_uncraft", this.page + 1, this.recipes.size(),
                inputCount / current.resultCount());
    }

    private UncraftingRecipe currentRecipe() {
        if (this.recipes.isEmpty()) {
            return null;
        }
        if (this.page < 0 || this.page >= this.recipes.size()) {
            return this.recipes.get(0);
        }
        return this.recipes.get(this.page);
    }

    private ItemStack stackOf(UncraftingRecipe.IngredientView ingredient) {
        ResourceLocation key = ResourceLocation.tryParse(ingredient.type());
        if (key == null) {
            return ItemStack.EMPTY;
        }
        var item = BuiltInRegistries.ITEM.getValue(key);
        if (item == Items.AIR) {
            return ItemStack.EMPTY;
        }
        return new ItemStack(item, ingredient.count());
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            if (isBirthday()
                    && isHovering(birthdayButtonX(), birthdayButtonY(), birthdayButtonWidth(), BIRTHDAY_BUTTON_HEIGHT, mouseX, mouseY)) {
                openBirthdayLinks();
                return true;
            }
            if (this.recipes.size() > 1) {
                if (isHovering(PREV_X, PREV_Y, BUTTON_SIZE, BUTTON_SIZE, mouseX, mouseY)) {
                    this.page = (this.page - 1 + this.recipes.size()) % this.recipes.size();
                    return true;
                }
                if (isHovering(NEXT_X, NEXT_Y, BUTTON_SIZE, BUTTON_SIZE, mouseX, mouseY)) {
                    this.page = (this.page + 1) % this.recipes.size();
                    return true;
                }
            }

            UncraftingRecipe current = currentRecipe();
            if (current != null) {
                for (int i = 0; i < 9; i++) {
                    if (current.grid().get(i).isEmpty()) {
                        continue;
                    }
                    int col = i % 3;
                    int row = i / 3;
                    int x = OUTPUT_X + col * 18;
                    int y = OUTPUT_Y + row * 18;
                    if (isHovering(x, y, 16, 16, mouseX, mouseY)) {
                        UncraftingTable.SEND_UNCRAFT.accept(current.recipeId());
                        return true;
                    }
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }
}
