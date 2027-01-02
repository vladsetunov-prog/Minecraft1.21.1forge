package com.vlad.industrial;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.fml.DistExecutor;

public record GasPacket(int oxygen, int smoke, int dust) {
    public static void encode(GasPacket packet, FriendlyByteBuf buffer) {
        buffer.writeVarInt(packet.oxygen);
        buffer.writeVarInt(packet.smoke);
        buffer.writeVarInt(packet.dust);
    }

    public static GasPacket decode(FriendlyByteBuf buffer) {
        return new GasPacket(buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt());
    }

    public static void handle(GasPacket packet, CustomPayloadEvent.Context context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> GasHud.accept(packet));
    }
}
