package me.loongly.mods.uncraftingtable.forge.compat.sb;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import net.minecraftforge.registries.RegisterEvent;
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
    public static RegistryObject<Item> UNCRAFTING_UPGRADE;

    private SbUncraftingCompat() {
    }

    public static void init(IEventBus modBus) {
        DeferredRegister<Item> items = DeferredRegister.create(ForgeRegistries.ITEMS, SB_NAMESPACE);
        UNCRAFTING_UPGRADE = items.register("uncrafting_upgrade", UncraftingUpgradeItem::new);
        items.register(modBus);

        modBus.addListener(SbUncraftingCompat::registerContainers);
        modBus.addListener(SbUncraftingCompat::addCreativeTabItems);

        if (FMLEnvironment.dist.isClient()) {
            modBus.addListener(SbUncraftingCompat::onClientSetup);
        }
    }

    private static void registerContainers(RegisterEvent event) {
        if (event.getRegistryKey().equals(Registries.MENU)) {
            UpgradeContainerRegistry.register(UNCRAFTING_UPGRADE.getId(), UncraftingUpgradeContainer.TYPE);
        }
    }

    private static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> UpgradeGuiManager.registerTab(UncraftingUpgradeContainer.TYPE, UncraftingUpgradeTab::new));
    }

    private static void addCreativeTabItems(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES
                || event.getTab() == ModItems.CREATIVE_TAB.get()) {
            event.accept(UNCRAFTING_UPGRADE.get());
        }
    }
}