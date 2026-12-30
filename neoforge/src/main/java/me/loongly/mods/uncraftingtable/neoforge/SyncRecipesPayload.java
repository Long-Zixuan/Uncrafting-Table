package me.loongly.mods.uncraftingtable.neoforge;

import io.netty.buffer.ByteBuf;
import me.loongly.mods.uncraftingtable.common.UncraftingRecipe;
import me.loongly.mods.uncraftingtable.common.UncraftingTable;
import me.loongly.mods.uncraftingtable.common.menu.UncraftingTableMenu;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;

/**
 * Server-to-client recipe list for the uncrafting table menu.
 */
public record SyncRecipesPayload(List<UncraftingRecipe> recipes) implements CustomPacketPayload {

    public static final Type<SyncRecipesPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(UncraftingTable.MOD_ID, "sync_recipes"));

    public static final StreamCodec<ByteBuf, SyncRecipesPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.collection(ArrayList::new, UncraftingRecipe.STREAM_CODEC), SyncRecipesPayload::recipes,
            SyncRecipesPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(SyncRecipesPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player().containerMenu instanceof UncraftingTableMenu menu) {
                menu.receiveRecipes(payload.recipes());
            }
        });
    }
}
