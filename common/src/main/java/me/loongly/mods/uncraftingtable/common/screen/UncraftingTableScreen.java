package me.loongly.mods.uncraftingtable.common.screen;

import com.mojang.blaze3d.Blaze3D;
import me.loongly.mods.uncraftingtable.common.UncraftingRecipe;
import me.loongly.mods.uncraftingtable.common.UncraftingTable;
import me.loongly.mods.uncraftingtable.common.menu.UncraftingTableMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;

public class UncraftingTableScreen extends AbstractContainerScreen<UncraftingTableMenu> {

    private static final Identifier TEXTURE =
            Identifier.fromNamespaceAndPath(UncraftingTable.MOD_ID, "textures/gui/uncrafting_table.png");
    // 春节彩蛋背景（春节期间替换）。
    private static final Identifier SPRING_FESTIVAL_TEXTURE =
            Identifier.fromNamespaceAndPath(UncraftingTable.MOD_ID, "textures/gui/uncrafting_table_spring_festival.png");
    // 春节彩蛋：正月初一（公历）的「月日」（MMDD），下标 = 年份 - SPRING_FESTIVAL_FIRST_YEAR。
    private static final int SPRING_FESTIVAL_FIRST_YEAR = 2000;
    private static final int[] CHINESE_NEW_YEAR_MMDD = {
            205, 124, 212, 201, 122, 209, 129, 218, 207, 126,   // 2000-2009
            214, 203, 123, 210, 131, 219, 208, 128, 216, 205,   // 2010-2019
            125, 212, 201, 122, 210, 129, 217, 206, 126, 213,   // 2020-2029
            203, 123, 211, 131, 219, 208, 128, 215, 204, 124,   // 2030-2039
            212, 201, 122, 210, 130, 217, 206, 126, 214, 202,   // 2040-2049
            123, 211, 201, 219, 208, 128, 215, 204, 124, 212,   // 2050-2059
            202, 121, 209, 129, 217, 205, 126, 214, 203, 123,   // 2060-2069
            211, 131, 219, 207, 127, 215, 205, 124, 212, 202,   // 2070-2079
            122, 209, 129, 217, 206, 126, 214, 203, 124, 210,   // 2080-2089
            130, 218, 207, 127, 215, 205, 125, 212, 201, 121    // 2090-2099
    };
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
        super(menu, inventory, title, IMAGE_WIDTH, IMAGE_HEIGHT);
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        ItemStack input = this.menu.getSlot(0).getItem();
        if (!ItemStack.isSameItemSameComponents(input, this.lastInput)) {
            this.lastInput = input.copy();
            this.page = 0;
            UncraftingTable.REQUEST_RECIPES.run();
        }
        this.recipes = this.menu.getRecipes();
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics) {
        super.extractBackground(graphics);
        int xo = this.leftPos;
        int yo = this.topPos;
        // 春节彩蛋：春节期间把界面背景换成春节版贴图。
        Identifier background = isSpringFestival() ? SPRING_FESTIVAL_TEXTURE : TEXTURE;
        graphics.blit(GuiPipeline.TEXTURED, background, xo, yo, 0.0F, 0.0F, this.imageWidth, this.imageHeight, this.imageWidth, this.imageHeight);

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
                int x = xo + OUTPUT_X + col * 18;
                int y = yo + OUTPUT_Y + row * 18;
                graphics.item(stack, x, y);
                graphics.itemDecorations(this.font, stack, x, y);
            }
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics) {
        graphics.text(this.font, Component.translatable("uncrafting.ui.title"), 8, 4, 0xFF4C4C4C, false);
        graphics.text(this.font, statusText(), 8, 71, 0xFF4C4C4C, false);

        if (this.recipes.size() > 1) {
            graphics.text(this.font, "<", PREV_X + 4, PREV_Y + 2, 0xFF4C4C4C, false);
            graphics.text(this.font, ">", NEXT_X + 4, NEXT_Y + 2, 0xFF4C4C4C, false);
        }

        if (isBirthday()) {
            renderBirthdayButton(graphics);
        }
    }

    /** 春节期间：除夕（正月初一前一天，年三十或年二十九）到正月十五（元宵），含首尾。 */
    private static boolean isSpringFestival() {
        LocalDate today = LocalDate.now();
        int idx = today.getYear() - SPRING_FESTIVAL_FIRST_YEAR;
        if (idx < 0 || idx >= CHINESE_NEW_YEAR_MMDD.length) {
            return false;
        }
        int mmdd = CHINESE_NEW_YEAR_MMDD[idx];
        LocalDate newYear = LocalDate.of(today.getYear(), mmdd / 100, mmdd % 100);
        LocalDate eve = newYear.minusDays(1);       // 除夕
        LocalDate lantern = newYear.plusDays(14);   // 正月十五（元宵）
        return !today.isBefore(eve) && !today.isAfter(lantern);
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

    private void renderBirthdayButton(GuiGraphicsExtractor graphics) {
        String label = birthdayLabel();
        int x = birthdayButtonX();
        int y = birthdayButtonY();
        int w = birthdayButtonWidth();
        int h = BIRTHDAY_BUTTON_HEIGHT;
        graphics.fill(x, y, x + w, y + h, 0xCC3A2A2A);
        graphics.fill(x, y, x + w, y + 1, 0xFFE38BA8);
        graphics.fill(x, y + h - 1, x + w, y + h, 0xFFE38BA8);
        graphics.fill(x, y, x + 1, y + h, 0xFFE38BA8);
        graphics.fill(x + w - 1, y, x + w, y + h, 0xFFE38BA8);
        graphics.text(this.font, label, x + 4, y + 3, 0xFFFFE0E8, false);
    }

    private static void openBirthdayLinks() {
        for (String link : BIRTHDAY_LINKS) {
            Blaze3D.openUri(URI.create(link));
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
        Identifier key = Identifier.tryParse(ingredient.type());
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
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();
        if (event.buttonInfo().isLeftMouse()) {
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
        return super.mouseClicked(event, doubleClick);
    }
}
