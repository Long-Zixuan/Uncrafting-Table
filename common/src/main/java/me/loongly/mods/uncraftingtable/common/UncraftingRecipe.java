package me.loongly.mods.uncraftingtable.common;

import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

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

    private static IngredientView resolve(Ingredient ingredient) {
        if (ingredient == null || ingredient.isEmpty()) {
            return new IngredientView("", 0);
        }
        ItemStack[] items = ingredient.getItems();
        if (items.length == 0 || items[0].isEmpty()) {
            return new IngredientView("", 0);
        }
        ItemStack first = items[0];
        String type = BuiltInRegistries.ITEM.getKey(first.getItem()).toString();
        if (type.equals("minecraft:air")) {
            return new IngredientView("", 0);
        }
        return new IngredientView(type, Math.max(1, first.getCount()));
    }
}
