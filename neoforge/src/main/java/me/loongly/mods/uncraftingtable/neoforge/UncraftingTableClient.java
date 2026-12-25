package me.loongly.mods.uncraftingtable.neoforge;

import me.loongly.mods.uncraftingtable.common.UncraftingTable;
import me.loongly.mods.uncraftingtable.common.screen.UncraftingTableScreen;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.client.registries.DependentDeferredRegister;

public final class UncraftingTableClient {

    private UncraftingTableClient() {
    }

    public static void init(IEventBus modBus) {
        UncraftingTable.SEND_UNCRAFT = recipeId -> ClientPacketDistributor.sendToServer(new UncraftPayload(recipeId));
        UncraftingTable.REQUEST_RECIPES = () -> ClientPacketDistributor.sendToServer(new RequestRecipesPayload());

        DependentDeferredRegister.MenuScreen screens = DependentDeferredRegister.createMenuScreens(UncraftingTable.MOD_ID);
        screens.registerScreen(UncraftingTableNeoForge.UNCRAFTING_TABLE_MENU, UncraftingTableScreen::new);
        screens.register(modBus);
    }
}
