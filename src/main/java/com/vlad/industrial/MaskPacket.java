package com.vlad.industrial;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.fml.DistExecutor;

/** Smoke level around a player who wears a gas mask. */
public record MaskPacket(int density) {
    public static void encode(MaskPacket packet, FriendlyByteBuf buffer) {
        buffer.writeVarInt(packet.density);
    }

    public static MaskPacket decode(FriendlyByteBuf buffer) {
        return new MaskPacket(buffer.readVarInt());
    }

    public static void handle(MaskPacket packet, CustomPayloadEvent.Context context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> GasMaskClient.accept(packet.density));
    }
}
