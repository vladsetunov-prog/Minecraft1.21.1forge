package com.vlad.industrial;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.fml.DistExecutor;

/** All soot of one chunk. */
public record SootPacket(long chunk, long[] positions, byte[] masks) {
    public static void encode(SootPacket packet, FriendlyByteBuf buffer) {
        buffer.writeLong(packet.chunk);
        buffer.writeLongArray(packet.positions);
        buffer.writeByteArray(packet.masks);
    }

    public static SootPacket decode(FriendlyByteBuf buffer) {
        return new SootPacket(buffer.readLong(), buffer.readLongArray(), buffer.readByteArray());
    }

    public static void handle(SootPacket packet, CustomPayloadEvent.Context context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> SootRenderer.accept(packet));
    }
}
