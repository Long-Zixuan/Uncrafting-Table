package me.loongly.mods.uncraftingtable.neoforge.compat.sb;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.RegisterEvent;
import net.p3pp3rf1y.sophisticatedbackpacks.init.ModItems;
import net.p3pp3rf1y.sophisticatedcore.client.gui.UpgradeGuiManager;
import net.p3pp3rf1y.sophisticatedcore.common.gui.UpgradeContainerRegistry;

/**
 * Optional Sophisticated Backpacks integration. Only invoked when
 * {@code sophisticatedcore} and {@code sophisticatedbackpacks} are both present, so the
 * core Uncrafting Table keeps running without them.
 */
public final class SbUncraftingCompat {

    public static final String SB_NAMESPACE = "sophisticatedbackpacks";
    public static DeferredHolder<Item, UncraftingUpgradeItem> UNCRAFTING_UPGRADE;

    private SbUncraftingCompat() {
    }

    public static void init(IEventBus modBus) {
        DeferredRegister.Items items = DeferredRegister.createItems(SB_NAMESPACE);
        UNCRAFTING_UPGRADE = items.registerItem("uncrafting_upgrade", UncraftingUpgradeItem::new);
        items.register(modBus);

        modBus.addListener(SbUncraftingCompat::registerContainers);
        modBus.addListener(SbUncraftingCompat::registerPayloads);
        modBus.addListener(SbUncraftingCompat::addCreativeTabItems);

        if (FMLEnvironment.dist.isClient()) {
            modBus.addListener(SbUncraftingCompat::registerMenuScreens);
        }
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(SyncUpgradeRecipesPayload.TYPE, SyncUpgradeRecipesPayload.STREAM_CODEC, SyncUpgradeRecipesPayload::handle);
    }

    private static void registerContainers(RegisterEvent event) {
        if (event.getRegistryKey().equals(Registries.MENU)) {
            UpgradeContainerRegistry.register(UNCRAFTING_UPGRADE.getId(), UncraftingUpgradeContainer.TYPE);
        }
    }

    private static void registerMenuScreens(RegisterMenuScreensEvent event) {
        UpgradeGuiManager.registerTab(UncraftingUpgradeContainer.TYPE, UncraftingUpgradeTab::new);
    }

    private static void addCreativeTabItems(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES
                || event.getTab() == ModItems.CREATIVE_TAB.get()) {
            event.accept(UNCRAFTING_UPGRADE.get());
        }
    }
}
