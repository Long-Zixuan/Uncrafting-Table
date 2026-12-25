package me.loongly.mods.uncraftingtable.neoforge;

import io.netty.buffer.ByteBuf;
import me.loongly.mods.uncraftingtable.common.UncraftingTable;
import me.loongly.mods.uncraftingtable.common.menu.UncraftingTableMenu;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Client-to-server "uncraft this recipe" request. Mirrors the LeviLamina companion
 * protocol {@code take_output} action (the client only sends the recipe id; the server
 * re-derives and validates the recipe from the current input).
 */
public record UncraftPayload(String recipeId) implements CustomPacketPayload {

    public static final Type<UncraftPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(UncraftingTable.MOD_ID, "uncraft"));

    public static final StreamCodec<ByteBuf, UncraftPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, UncraftPayload::recipeId,
            UncraftPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(UncraftPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            Player player = context.player();
            if (player.containerMenu instanceof UncraftingTableMenu menu) {
                menu.uncraft(payload.recipeId());
            }
        });
    }
}
