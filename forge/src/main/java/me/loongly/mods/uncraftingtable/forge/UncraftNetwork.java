package me.loongly.mods.uncraftingtable.forge;

import me.loongly.mods.uncraftingtable.common.UncraftingTable;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

public final class UncraftNetwork {

    private static final String PROTOCOL = "1";

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(UncraftingTable.MOD_ID, "main"),
            () -> PROTOCOL,
            PROTOCOL::equals,
            PROTOCOL::equals
    );

    private UncraftNetwork() {
    }

    public static void register() {
        int id = 0;
        CHANNEL.messageBuilder(UncraftPayload.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(UncraftPayload::encode)
                .decoder(UncraftPayload::decode)
                .consumerMainThread(UncraftPayload::handle)
                .add();
    }

    public static void sendToServer(UncraftPayload payload) {
        CHANNEL.sendToServer(payload);
    }
}