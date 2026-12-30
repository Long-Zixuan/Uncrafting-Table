package me.loongly.mods.uncraftingtable.forge;

import me.loongly.mods.uncraftingtable.common.UncraftingTable;
import me.loongly.mods.uncraftingtable.common.screen.UncraftingTableScreen;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

public final class UncraftingTableClient {

    private UncraftingTableClient() {
    }

    public static void init(IEventBus modBus) {
        UncraftingTable.SEND_UNCRAFT = recipeId -> UncraftNetwork.sendToServer(new UncraftPayload(recipeId));
        modBus.addListener(UncraftingTableClient::onClientSetup);
    }

    private static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> MenuScreens.register(UncraftingTable.MENU_TYPE.get(), UncraftingTableScreen::new));
    }
}