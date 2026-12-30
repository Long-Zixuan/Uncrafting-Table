package me.loongly.mods.uncraftingtable.common;

import java.util.List;

/**
 * 客户端缓存的「当前输入物品的拆解配方」。
 *
 * <p>1.21.4 起客户端不再持有完整配方表，配方只能由服务端查询后通过数据包下发，客户端
 * 收到后放进这里，{@code UncraftingTableScreen} 每 tick 读取。</p>
 */
public final class ClientRecipeCache {

    private static volatile List<UncraftingRecipe> recipes = List.of();

    private ClientRecipeCache() {
    }

    public static void set(List<UncraftingRecipe> list) {
        recipes = List.copyOf(list);
    }

    public static List<UncraftingRecipe> get() {
        return recipes;
    }

    public static void clear() {
        recipes = List.of();
    }
}
