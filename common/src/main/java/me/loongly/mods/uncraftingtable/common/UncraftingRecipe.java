package me.loongly.mods.uncraftingtable.common;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Reverse recipe lookup: given an input item, find every crafting-table recipe whose
 * result type matches it and expose the 3x3 ingredient grid.
 *
 * <p>This mirrors the LeviLamina {@code RecipeLookup} — including resolving item-tag
 * ingredients to their first concrete item and leaving third-party items untouched.</p>
 */
public record UncraftingRecipe(String recipeId, int resultCount, List<IngredientView> grid) {

    /** One grid cell of an uncraft recipe; {@code type} empty means an empty cell. */
    public record IngredientView(String type, int count) {
        public boolean isEmpty() {
            return type == null || type.isEmpty() || count <= 0;
        }
    }

    /** ProjectE item ids — plain strings, so there is no dependency on the ProjectE mod. */
    private static final String PROJECTE_TRANSMUTATION_TABLE = "projecte:transmutation_table";
    private static final String PROJECTE_PHILOSOPHERS_STONE = "projecte:philosophers_stone";

    /** c:chests common tag — its first entry is an ender chest; force uncrafting to give a normal chest. */
    private static final String CHESTS_TAG = "c:chests";
    private static final String CHEST_ITEM = "minecraft:chest";
    private static final TagKey<Item> CHESTS_TAG_KEY = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "chests"));

    public static List<UncraftingRecipe> find(Level level, ItemStack input) {
        List<UncraftingRecipe> out = new ArrayList<>();
        if (level == null || input.isEmpty()) {
            return out;
        }
        if (isDamaged(input)) {
            return out;
        }

        String inputType = BuiltInRegistries.ITEM.getKey(input.getItem()).toString();

        for (RecipeHolder<?> holder : level.getRecipeManager().getRecipes()) {
            Recipe<?> recipe = holder.value();
            if (!(recipe instanceof CraftingRecipe craftingRecipe)) {
                continue;
            }

            ItemStack result = craftingRecipe.getResultItem(level.registryAccess());
            if (result.isEmpty()) {
                continue;
            }
            String resultType = BuiltInRegistries.ITEM.getKey(result.getItem()).toString();
            if (!resultType.equals(inputType)) {
                continue;
            }

            int resultCount = Math.max(1, result.getCount());
            NonNullList<Ingredient> ingredients = craftingRecipe.getIngredients();
            Ingredient[] grid = new Ingredient[9];

            if (craftingRecipe instanceof ShapedRecipe shaped) {
                int width = shaped.getWidth();
                int height = shaped.getHeight();
                int idx = 0;
                for (int row = 0; row < height; row++) {
                    for (int col = 0; col < width; col++) {
                        if (idx < ingredients.size()) {
                            grid[row * 3 + col] = ingredients.get(idx);
                        }
                        idx++;
                    }
                }
            } else {
                for (int i = 0; i < ingredients.size() && i < 9; i++) {
                    grid[i] = ingredients.get(i);
                }
            }

            List<IngredientView> resolved = new ArrayList<>(9);
            for (int i = 0; i < 9; i++) {
                resolved.add(resolve(grid[i]));
            }

            // ProjectE's Transmutation Table recipe uses a Philosopher's Stone as a
            // catalyst that is not consumed — do not return it when uncrafting.
            // Only this one recipe is special-cased, by plain item-id strings.
            if (PROJECTE_TRANSMUTATION_TABLE.equals(resultType)) {
                for (int i = 0; i < 9; i++) {
                    if (PROJECTE_PHILOSOPHERS_STONE.equals(resolved.get(i).type())) {
                        resolved.set(i, new IngredientView("", 0));
                    }
                }
            }

            boolean any = false;
            for (IngredientView view : resolved) {
                if (!view.isEmpty()) {
                    any = true;
                }
            }
            if (!any) {
                continue;
            }

            out.add(new UncraftingRecipe(holder.id().toString(), resultCount, resolved));
        }
        return out;
    }

    /** True when the item has durability and it is not at full durability. */
    public static boolean isDamaged(ItemStack stack) {
        return stack.isDamageableItem() && stack.getDamageValue() > 0;
    }

    /** 判断这个原料是不是指定的标签型原料（只看标签 id，不涉及具体物品）。 */
    private static boolean isTag(Ingredient ingredient, String tagId) {
        if (ingredient.isCustom()) {
            return false;
        }
        for (Ingredient.Value value : ingredient.getValues()) {
            if (value instanceof Ingredient.TagValue tagValue && tagId.equals(tagValue.tag().location().toString())) {
                return true;
            }
        }
        return false;
    }

    /**
     * c:chests 标签判断。
     * 服务端配方里的原料是 TagValue（带 tag 信息）；但客户端同步配方时，Ingredient 的 tag 会被
     * 展开成普通物品列表（CONTENTS_STREAM_CODEC 编码的是 getItems()），tag 信息就丢了。
     * 所以这里再做一层兜底：如果原料的物品集合和 c:chests 标签内容完全一致，也认作 c:chests。
     * 这样客户端 UI 也会把末影箱换成普通箱子（与服务端发放一致）。
     */
    private static boolean isChestsTag(Ingredient ingredient) {
        if (ingredient.isCustom()) {
            return false;
        }
        if (isTag(ingredient, CHESTS_TAG)) {
            return true;
        }
        Optional<HolderSet.Named<Item>> tag = BuiltInRegistries.ITEM.getTag(CHESTS_TAG_KEY);
        if (tag.isEmpty()) {
            return false;
        }
        Set<Item> tagItems = new HashSet<>();
        for (Holder<Item> holder : tag.get()) {
            tagItems.add(holder.value());
        }
        if (tagItems.isEmpty()) {
            return false;
        }
        Set<Item> ingredientItems = new HashSet<>();
        for (ItemStack stack : ingredient.getItems()) {
            if (!stack.isEmpty()) {
                ingredientItems.add(stack.getItem());
            }
        }
        return ingredientItems.equals(tagItems);
    }

    /**
     * 把配方的一个原料（Ingredient）解析成拆解台 3×3 网格里的一格。
     * 原料可能是单个物品，也可能是标签（tag）——标签时会取它展开后的第一个物品。
     */
    private static IngredientView resolve(Ingredient ingredient) {
        // ingredient = 配方的这一格原料；为 null 或空（空格子）就直接返回空视图
        if (ingredient == null || ingredient.isEmpty()) {
            return new IngredientView("", 0); // "" = 空类型，0 = 数量 0 → 空格子
        }
        // items = 这个原料能接受的所有物品栈（标签会被展开成多项）；第 0 项就是选中的"代表物品"
        ItemStack[] items = ingredient.getItems();
        // 没有任何物品，或第一项是空栈 → 当作空格子
        if (items.length == 0 || items[0].isEmpty()) {
            return new IngredientView("", 0);
        }
        // first = 代表物品栈（后面只用它的物品类型和数量）
        ItemStack first = items[0];
        // type = first 的物品注册 id 字符串，例如 "minecraft:iron_ingot"
        String type = BuiltInRegistries.ITEM.getKey(first.getItem()).toString();
        // 物品 id 是空气 → 当作空格子
        if (type.equals("minecraft:air")) {
            return new IngredientView("", 0);
        }
        // 特例：c:chests 标签里排第一的是末影箱；拆解时把物品 id 换成普通箱子（数量仍用原来的 getCount()）
        if (isChestsTag(ingredient)) {
            type = CHEST_ITEM;
        }
        // 返回这一格的视图：type = 物品 id 字符串；count = 需要的数量（至少 1）
        return new IngredientView(type, Math.max(1, first.getCount()));
    }
}
