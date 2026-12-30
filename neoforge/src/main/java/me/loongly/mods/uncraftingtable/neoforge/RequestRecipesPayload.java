package me.loongly.mods.uncraftingtable.neoforge;

import io.netty.buffer.ByteBuf;
import me.loongly.mods.uncraftingtable.common.UncraftingTable;
import me.loongly.mods.uncraftingtable.common.menu.UncraftingTableMenu;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Client-to-server "recompute and send me the recipe list for the current input".
 */
public record RequestRecipesPayload() implements CustomPacketPayload {

    public static final Type<RequestRecipesPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(UncraftingTable.MOD_ID, "request_recipes"));

    public static final StreamCodec<ByteBuf, RequestRecipesPayload> STREAM_CODEC = StreamCodec.unit(new RequestRecipesPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(RequestRecipesPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player().containerMenu instanceof UncraftingTableMenu menu) {
                menu.refreshRecipes();
            }
        });
    }
}
