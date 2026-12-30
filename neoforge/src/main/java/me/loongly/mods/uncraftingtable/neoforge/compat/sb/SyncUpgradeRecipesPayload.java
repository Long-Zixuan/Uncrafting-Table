package me.loongly.mods.uncraftingtable.neoforge.compat.sb;

import io.netty.buffer.ByteBuf;
import me.loongly.mods.uncraftingtable.common.UncraftingRecipe;
import me.loongly.mods.uncraftingtable.common.UncraftingTable;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Server-to-client recipe list for an open uncrafting upgrade tab (1.21.4+ the client
 * has no recipe manager, so the server computes the list and pushes it).
 */
public record SyncUpgradeRecipesPayload(int containerId, String json) implements CustomPacketPayload {

    public static final Type<SyncUpgradeRecipesPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(UncraftingTable.MOD_ID, "sync_upgrade_recipes"));

    public static final StreamCodec<ByteBuf, SyncUpgradeRecipesPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.INT, SyncUpgradeRecipesPayload::containerId,
            ByteBufCodecs.STRING_UTF8, SyncUpgradeRecipesPayload::json,
            SyncUpgradeRecipesPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(SyncUpgradeRecipesPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            UncraftingUpgradeContainer container = UncraftingUpgradeContainer.CLIENT_CONTAINERS.get(payload.containerId());
            if (container != null) {
                container.receiveRecipes(UncraftingRecipe.listFromJson(payload.json()));
            }
        });
    }
}