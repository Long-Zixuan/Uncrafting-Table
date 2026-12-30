package me.loongly.mods.uncraftingtable.forge;

import me.loongly.mods.uncraftingtable.common.menu.UncraftingTableMenu;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Client-to-server "uncraft this recipe" request.
 */
public record UncraftPayload(String recipeId) {

    public static void encode(UncraftPayload payload, FriendlyByteBuf buf) {
        buf.writeUtf(payload.recipeId());
    }

    public static UncraftPayload decode(FriendlyByteBuf buf) {
        return new UncraftPayload(buf.readUtf());
    }

    public static void handle(UncraftPayload payload, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if (player != null && player.containerMenu instanceof UncraftingTableMenu menu) {
                menu.uncraft(payload.recipeId());
            }
        });
        context.setPacketHandled(true);
    }
}