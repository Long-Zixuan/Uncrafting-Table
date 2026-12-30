package me.loongly.mods.uncraftingtable.common;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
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
 * <p>1.21.4: recipes changed a lot (the client no longer receives the full recipe list).
 * {@link #find} therefore only works on the server side (where the RecipeManager lives);
 * the result is serialized and sent to the client, which caches it in
 * {@link ClientRecipeCache} for the screen to display.</p>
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

    public static List<UncraftingRecipe> find(Level level, ItemStack input) {
        List<UncraftingRecipe> out = new ArrayList<>();
        if (level == null || input.isEmpty()) {
            return out;
        }
        if (isDamaged(input)) {
            return out;
        }

        String inputType = BuiltInRegistries.ITEM.getKey(input.getItem()).toString();

        // 1.21.2+: the client has no full recipe list any more. Only the server can look up
        // recipes; the list is pushed to the client via a payload (ClientRecipeCache).
        MinecraftServer server = level.getServer();
        if (server == null) {
            return out;
        }

        for (RecipeHolder<?> holder : server.getRecipeManager().getRecipes()) {
            Recipe<?> recipe = holder.value();

            Ingredient[] grid = new Ingredient[9];
            ItemStack result;

            if (recipe instanceof ShapedRecipe shaped) {
                result = shaped.assemble(CraftingInput.EMPTY, level.registryAccess());
                List<Optional<Ingredient>> ingredients = shaped.getIngredients();
                int width = shaped.getWidth();
                int height = shaped.getHeight();
                int idx = 0;
                for (int row = 0; row < height; row++) {
                    for (int col = 0; col < width; col++) {
                        if (idx < ingredients.size()) {
                            grid[row * 3 + col] = ingredients.get(idx).orElse(null);
                        }
                        idx++;
                    }
                }
            } else if (recipe instanceof ShapelessRecipe shapeless) {
                result = shapeless.assemble(CraftingInput.EMPTY, level.registryAccess());
                List<Ingredient> ingredients = shapeless.placementInfo().ingredients();
                for (int i = 0; i < ingredients.size() && i < 9; i++) {
                    grid[i] = ingredients.get(i);
                }
            } else {
                continue;
            }

            if (result.isEmpty()) {
                continue;
            }
            String resultType = BuiltInRegistries.ITEM.getKey(result.getItem()).toString();
            if (!resultType.equals(inputType)) {
                continue;
            }

            int resultCount = Math.max(1, result.getCount());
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
        Optional<TagKey<Item>> key = ingredient.getValues().unwrapKey();
        return key.isPresent() && tagId.equals(key.get().location().toString());
    }

    /**
     * c:chests 标签判断。
     * 服务端配方里的原料是 tag 原料（带 tag 信息）；但同步到客户端后 tag 信息可能丢失，
     * 所以这里再做一层兜底：如果原料的物品集合和 c:chests 标签内容完全一致，也认作 c:chests。
     */
    private static boolean isChestsTag(Ingredient ingredient) {
        if (ingredient.isCustom()) {
            return false;
        }
        if (isTag(ingredient, CHESTS_TAG)) {
            return true;
        }
        Set<Item> tagItems = new HashSet<>();
        BuiltInRegistries.ITEM.getTags()
                .filter(named -> CHESTS_TAG.equals(named.key().location().toString()))
                .findFirst()
                .ifPresent(named -> named.forEach(holder -> tagItems.add(holder.value())));
        if (tagItems.isEmpty()) {
            return false;
        }
        Set<Item> ingredientItems = new HashSet<>();
        ingredient.getValues().stream().forEach(holder -> ingredientItems.add(holder.value()));
        return ingredientItems.equals(tagItems);
    }

    /**
     * 把配方的一个原料（Ingredient）解析成拆解台 3×3 网格里的一格。
     * 原料可能是单个物品，也可能是标签（tag）——标签时会取它展开后的第一个物品。
     */
    private static IngredientView resolve(Ingredient ingredient) {
        if (ingredient == null || ingredient.isEmpty()) {
            return new IngredientView("", 0);
        }
        // 特例：c:chests 标签里排第一的是末影箱；拆解时把物品 id 换成普通箱子。
        if (isChestsTag(ingredient)) {
            return new IngredientView(CHEST_ITEM, 1);
        }

        Holder<Item> first;
        if (ingredient.isCustom()) {
            first = ingredient.items().findFirst().orElse(null);
        } else {
            first = ingredient.getValues().stream().findFirst().orElse(null);
        }
        if (first == null) {
            return new IngredientView("", 0);
        }
        String type = BuiltInRegistries.ITEM.getKey(first.value()).toString();
        if (type.equals("minecraft:air")) {
            return new IngredientView("", 0);
        }
        return new IngredientView(type, 1);
    }

    // ---- 客户端同步用的 JSON 编码（服务端算好配方列表 → 发字符串给客户端）----

    public static String listToJson(List<UncraftingRecipe> recipes) {
        JsonArray arr = new JsonArray();
        for (UncraftingRecipe recipe : recipes) {
            JsonObject obj = new JsonObject();
            obj.addProperty("id", recipe.recipeId());
            obj.addProperty("resultCount", recipe.resultCount());
            JsonArray grid = new JsonArray();
            for (IngredientView cell : recipe.grid()) {
                JsonObject c = new JsonObject();
                c.addProperty("type", cell.type() == null ? "" : cell.type());
                c.addProperty("count", cell.count());
                grid.add(c);
            }
            obj.add("grid", grid);
            arr.add(obj);
        }
        return arr.toString();
    }

    public static List<UncraftingRecipe> listFromJson(String json) {
        List<UncraftingRecipe> out = new ArrayList<>();
        if (json == null || json.isEmpty()) {
            return out;
        }
        JsonElement root;
        try {
            root = JsonParser.parseString(json);
        } catch (RuntimeException e) {
            return out;
        }
        if (!root.isJsonArray()) {
            return out;
        }
        for (JsonElement element : root.getAsJsonArray()) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject obj = element.getAsJsonObject();
            String id = obj.has("id") ? obj.get("id").getAsString() : "";
            int resultCount = obj.has("resultCount") ? obj.get("resultCount").getAsInt() : 1;
            List<IngredientView> grid = new ArrayList<>(9);
            if (obj.has("grid") && obj.get("grid").isJsonArray()) {
                for (JsonElement cellEl : obj.getAsJsonArray("grid")) {
                    JsonObject cell = cellEl.getAsJsonObject();
                    String type = cell.has("type") ? cell.get("type").getAsString() : "";
                    int count = cell.has("count") ? cell.get("count").getAsInt() : 0;
                    grid.add(new IngredientView(type, count));
                }
            }
            while (grid.size() < 9) {
                grid.add(new IngredientView("", 0));
            }
            out.add(new UncraftingRecipe(id, resultCount, grid));
        }
        return out;
    }
}
