package me.loongly.mods.uncraftingtable.common;

import me.loongly.mods.uncraftingtable.common.block.UncraftingTableBlockEntity;
import me.loongly.mods.uncraftingtable.common.menu.UncraftingTableMenu;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.entity.BlockEntityType;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Shared constants and platform-populated registry handles.
 *
 * <p>The {@code common} module is source-shared between NeoForge and Fabric, so any
 * loader-specific object (block entity type, menu type, networking) is injected here
 * by the platform module during registration.</p>
 */
public final class UncraftingTable {
    public static final String MOD_ID = "uncrafting_table";

    /** Populated by the platform module (DeferredRegister / Registry). */
    public static Supplier<BlockEntityType<UncraftingTableBlockEntity>> BLOCK_ENTITY_TYPE = () -> null;

    /** Populated by the platform module (DeferredRegister / Registry). */
    public static Supplier<MenuType<UncraftingTableMenu>> MENU_TYPE = () -> null;

    /**
     * Populated by the platform module. Sends a client-to-server "uncraft this recipe"
     * request. Mirrors the LeviLamina companion protocol action {@code take_output}.
     */
    public static Consumer<String> SEND_UNCRAFT = recipeId -> {};

    /** Populated by the platform module. Requests the recipe list for the current input. */
    public static Runnable REQUEST_RECIPES = () -> {};

    /** Populated by the platform module. Sends the computed recipe list back to a player. */
    public static BiConsumer<Player, List<UncraftingRecipe>> SEND_RECIPES = (player, recipes) -> {};

    private UncraftingTable() {
    }
}
