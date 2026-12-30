package me.loongly.mods.uncraftingtable.neoforge;

import me.loongly.mods.uncraftingtable.common.UncraftingTable;
import me.loongly.mods.uncraftingtable.common.screen.UncraftingTableScreen;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

public final class UncraftingTableClient {

    private UncraftingTableClient() {
    }

    public static void init(IEventBus modBus) {
        UncraftingTable.SEND_UNCRAFT = recipeId -> ClientPacketDistributor.sendToServer(new UncraftPayload(recipeId));
        UncraftingTable.REQUEST_RECIPES = () -> ClientPacketDistributor.sendToServer(new RequestRecipesPayload());

        modBus.addListener(UncraftingTableClient::registerScreens);
    }

    private static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(UncraftingTable.MENU_TYPE.get(), UncraftingTableScreen::new);
    }
}