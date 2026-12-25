package me.loongly.mods.uncraftingtable.neoforge;

import me.loongly.mods.uncraftingtable.common.UncraftingTable;
import me.loongly.mods.uncraftingtable.common.block.UncraftingTableBlock;
import me.loongly.mods.uncraftingtable.common.block.UncraftingTableBlockEntity;
import me.loongly.mods.uncraftingtable.common.menu.UncraftingTableMenu;
import me.loongly.mods.uncraftingtable.neoforge.compat.sb.SbUncraftingCompat;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(UncraftingTable.MOD_ID)
public class UncraftingTableNeoForge {

    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, UncraftingTable.MOD_ID);
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, UncraftingTable.MOD_ID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, UncraftingTable.MOD_ID);
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, UncraftingTable.MOD_ID);

    public static final DeferredHolder<Block, UncraftingTableBlock> UNCRAFTING_TABLE_BLOCK = BLOCKS.register("uncrafting_table",
            () -> new UncraftingTableBlock(BlockBehaviour.Properties.of().strength(2.5F).sound(SoundType.WOOD)));

    public static final DeferredHolder<Item, BlockItem> UNCRAFTING_TABLE_ITEM = ITEMS.register("uncrafting_table",
            () -> new BlockItem(UNCRAFTING_TABLE_BLOCK.get(), new Item.Properties()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<UncraftingTableBlockEntity>> UNCRAFTING_TABLE_BE =
            BLOCK_ENTITIES.register("uncrafting_table",
                    () -> BlockEntityType.Builder.of(UncraftingTableBlockEntity::new, UNCRAFTING_TABLE_BLOCK.get()).build(null));

    public static final DeferredHolder<MenuType<?>, MenuType<UncraftingTableMenu>> UNCRAFTING_TABLE_MENU =
            MENUS.register("uncrafting_table", () -> IMenuTypeExtension.create(UncraftingTableMenu::fromBuffer));

    public UncraftingTableNeoForge(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        MENUS.register(modBus);

        UncraftingTable.BLOCK_ENTITY_TYPE = UNCRAFTING_TABLE_BE;
        UncraftingTable.MENU_TYPE = UNCRAFTING_TABLE_MENU;
        UncraftingTable.SEND_UNCRAFT = recipeId -> PacketDistributor.sendToServer(new UncraftPayload(recipeId));

        modBus.addListener(this::registerPayloads);
        modBus.addListener(this::addCreativeTabItems);

        if (FMLEnvironment.dist.isClient()) {
            UncraftingTableClient.init(modBus);
        }

        if (ModList.get().isLoaded("sophisticatedbackpacks") && ModList.get().isLoaded("sophisticatedcore")) {
            SbUncraftingCompat.init(modBus);
        }
    }

    private void registerPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(UncraftPayload.TYPE, UncraftPayload.STREAM_CODEC, UncraftPayload::handle);
    }

    private void addCreativeTabItems(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.accept(UNCRAFTING_TABLE_ITEM.get());
        }
    }
}
