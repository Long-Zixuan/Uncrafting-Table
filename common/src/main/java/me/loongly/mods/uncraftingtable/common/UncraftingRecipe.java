package me.loongly.mods.uncraftingtable.common;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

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
        public static final StreamCodec<ByteBuf, IngredientView> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, IngredientView::type,
                ByteBufCodecs.INT, IngredientView::count,
                IngredientView::new);

        public boolean isEmpty() {
            return type == null || type.isEmpty() || count <= 0;
        }
    }

    public static final StreamCodec<ByteBuf, UncraftingRecipe> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, UncraftingRecipe::recipeId,
            ByteBufCodecs.INT, UncraftingRecipe::resultCount,
            ByteBufCodecs.collection(ArrayList::new, IngredientView.STREAM_CODEC), UncraftingRecipe::grid,
            UncraftingRecipe::new);

    /** ProjectE item ids — plain strings, so there is no dependency on the ProjectE mod. */
    private static final String PROJECTE_TRANSMUTATION_TABLE = "projecte:transmutation_table";
    private static final String PROJECTE_PHILOSOPHERS_STONE = "projecte:philosophers_stone";

    /** c:chests common tag — its first entry is an ender chest; force uncrafting to give a normal chest. */
    private static final String CHESTS_TAG = "c:chests";
    private static final String CHEST_ITEM = "minecraft:chest";

    public static List<UncraftingRecipe> find(Level level, ItemStack input) {
        List<UncraftingRecipe> out = new ArrayList<>();
        if (level == null || input.isEmpty()) {
            return out;
        }
        if (isDamaged(input)) {
            return out;
        }

        String inputType = BuiltInRegistries.ITEM.getKey(input.getItem()).toString();

        for (RecipeHolder<?> holder : ((RecipeManager) level.recipeAccess()).getRecipes()) {
            Recipe<?> recipe = holder.value();
            if (!(recipe instanceof CraftingRecipe craftingRecipe)) {
                continue;
            }
            // Special recipes (no static result) cannot be assembled from an empty input.
            if (!(craftingRecipe instanceof ShapedRecipe) && !(craftingRecipe instanceof ShapelessRecipe)) {
                continue;
            }

            ItemStack result = craftingRecipe.assemble(CraftingInput.EMPTY);
            if (result.isEmpty()) {
                continue;
            }
            String resultType = BuiltInRegistries.ITEM.getKey(result.getItem()).toString();
            if (!resultType.equals(inputType)) {
                continue;
            }

            int resultCount = Math.max(1, result.getCount());
            Ingredient[] grid = new Ingredient[9];

            if (craftingRecipe instanceof ShapedRecipe shaped) {
                int width = shaped.getWidth();
                int height = shaped.getHeight();
                List<Optional<Ingredient>> ingredients = shaped.getIngredients();
                int idx = 0;
                for (int row = 0; row < height; row++) {
                    for (int col = 0; col < width; col++) {
                        if (idx < ingredients.size()) {
                            grid[row * 3 + col] = ingredients.get(idx).orElse(null);
                        }
                        idx++;
                    }
                }
            } else {
                List<Ingredient> ingredients = craftingRecipe.placementInfo().ingredients();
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

            out.add(new UncraftingRecipe(holder.id().identifier().toString(), resultCount, resolved));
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
        return ingredient.getValues().unwrapKey()
                .map(key -> tagId.equals(key.location().toString()))
                .orElse(false);
    }

    private static IngredientView resolve(Ingredient ingredient) {
        if (ingredient == null || ingredient.isEmpty()) {
            return new IngredientView("", 0);
        }
        return ingredient.items().findFirst()
                .map(holder -> {
                    String type = BuiltInRegistries.ITEM.getKey(holder.value()).toString();
                    if (type.equals("minecraft:air")) {
                        return new IngredientView("", 0);
                    }
                    // c:chests 标签里排第一的是末影箱；拆解时把物品 id 换成普通箱子
                    if (isTag(ingredient, CHESTS_TAG)) {
                        type = CHEST_ITEM;
                    }
                    return new IngredientView(type, 1);
                })
                .orElse(new IngredientView("", 0));
    }
}
