package com.vlad.industrial;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.SimpleChannel;

public final class Net {
    public static final SimpleChannel CHANNEL = ChannelBuilder
            .named(ResourceLocation.fromNamespaceAndPath(IndustrialMod.MODID, "main"))
            .networkProtocolVersion(2)
            .simpleChannel();

    private Net() {
    }

    public static void register() {
        CHANNEL.messageBuilder(SootPacket.class, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(SootPacket::encode)
                .decoder(SootPacket::decode)
                .consumerMainThread(SootPacket::handle)
                .add();
        CHANNEL.messageBuilder(MaskPacket.class, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(MaskPacket::encode)
                .decoder(MaskPacket::decode)
                .consumerMainThread(MaskPacket::handle)
                .add();
        CHANNEL.messageBuilder(GasPacket.class, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(GasPacket::encode)
                .decoder(GasPacket::decode)
                .consumerMainThread(GasPacket::handle)
                .add();
    }
}
