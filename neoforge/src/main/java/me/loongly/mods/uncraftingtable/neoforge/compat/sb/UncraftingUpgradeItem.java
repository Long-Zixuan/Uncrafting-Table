package me.loongly.mods.uncraftingtable.neoforge.compat.sb;

import net.minecraft.world.item.Item;
import net.p3pp3rf1y.sophisticatedbackpacks.Config;
import net.p3pp3rf1y.sophisticatedcore.upgrades.IUpgradeItem;
import net.p3pp3rf1y.sophisticatedcore.upgrades.UpgradeItemBase;
import net.p3pp3rf1y.sophisticatedcore.upgrades.UpgradeType;

import java.util.List;

/**
 * Sophisticated Backpacks "uncrafting upgrade" item — adds an uncrafting table to a
 * backpack. Registered under the {@code sophisticatedbackpacks} namespace so the base
 * mod recognises it, and only loaded when Sophisticated Backpacks is present.
 */
public class UncraftingUpgradeItem extends UpgradeItemBase<UncraftingUpgradeWrapper> {

    private static final UpgradeType<UncraftingUpgradeWrapper> TYPE = new UpgradeType<>(UncraftingUpgradeWrapper::new);

    public UncraftingUpgradeItem(Item.Properties properties) {
        super(Config.SERVER.maxUpgradesPerStorage, properties);
    }

    @Override
    public UpgradeType<UncraftingUpgradeWrapper> getType() {
        return TYPE;
    }

    @Override
    public List<IUpgradeItem.UpgradeConflictDefinition> getUpgradeConflicts() {
        return List.of();
    }
}
