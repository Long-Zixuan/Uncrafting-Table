package me.loongly.mods.uncraftingtable.forge;

import me.loongly.mods.uncraftingtable.common.UncraftingTable;
import me.loongly.mods.uncraftingtable.common.block.UncraftingTableBlock;
import me.loongly.mods.uncraftingtable.common.block.UncraftingTableBlockEntity;
import me.loongly.mods.uncraftingtable.common.menu.UncraftingTableMenu;
import me.loongly.mods.uncraftingtable.forge.compat.sb.SbUncraftingCompat;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod(UncraftingTable.MOD_ID)
public class UncraftingTableForge {

    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, UncraftingTable.MOD_ID);
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, UncraftingTable.MOD_ID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, UncraftingTable.MOD_ID);
    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(ForgeRegistries.MENU_TYPES, UncraftingTable.MOD_ID);

    public static final RegistryObject<UncraftingTableBlock> UNCRAFTING_TABLE_BLOCK = BLOCKS.register("uncrafting_table",
            () -> new UncraftingTableBlock(BlockBehaviour.Properties.of().strength(2.5F).sound(SoundType.WOOD)));

    public static final RegistryObject<Item> UNCRAFTING_TABLE_ITEM = ITEMS.register("uncrafting_table",
            () -> new BlockItem(UNCRAFTING_TABLE_BLOCK.get(), new Item.Properties()));

    public static final RegistryObject<BlockEntityType<UncraftingTableBlockEntity>> UNCRAFTING_TABLE_BE =
            BLOCK_ENTITIES.register("uncrafting_table",
                    () -> BlockEntityType.Builder.of(UncraftingTableBlockEntity::new, UNCRAFTING_TABLE_BLOCK.get()).build(null));

    public static final RegistryObject<MenuType<UncraftingTableMenu>> UNCRAFTING_TABLE_MENU =
            MENUS.register("uncrafting_table", () -> IForgeMenuType.create(UncraftingTableMenu::fromBuffer));

    public UncraftingTableForge() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        MENUS.register(modBus);

        UncraftingTable.BLOCK_ENTITY_TYPE = UNCRAFTING_TABLE_BE;
        UncraftingTable.MENU_TYPE = UNCRAFTING_TABLE_MENU;

        modBus.addListener(this::addCreativeTabItems);

        UncraftNetwork.register();

        if (FMLEnvironment.dist.isClient()) {
            UncraftingTableClient.init(modBus);
        }

        if (ModList.get().isLoaded("sophisticatedbackpacks") && ModList.get().isLoaded("sophisticatedcore")) {
            SbUncraftingCompat.init(modBus);
        }
    }

    private void addCreativeTabItems(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.accept(UNCRAFTING_TABLE_ITEM.get());
        }
    }
}