package me.loongly.mods.uncraftingtable.neoforge;

import io.netty.buffer.ByteBuf;
import me.loongly.mods.uncraftingtable.common.ClientRecipeCache;
import me.loongly.mods.uncraftingtable.common.UncraftingRecipe;
import me.loongly.mods.uncraftingtable.common.UncraftingTable;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Server-to-client: the uncraft recipes for the current input item (1.21.4+ the client no
 * longer has the full recipe list, so the server computes and pushes them).
 */
public record UncraftRecipeListPayload(String json) implements CustomPacketPayload {

    public static final Type<UncraftRecipeListPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(UncraftingTable.MOD_ID, "uncraft_recipes"));

    public static final StreamCodec<ByteBuf, UncraftRecipeListPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, UncraftRecipeListPayload::json,
            UncraftRecipeListPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(UncraftRecipeListPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> ClientRecipeCache.set(UncraftingRecipe.listFromJson(payload.json())));
    }
}