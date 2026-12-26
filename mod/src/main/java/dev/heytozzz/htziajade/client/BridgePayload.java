package dev.heytozzz.htziajade.client;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record BridgePayload(byte[] data) implements CustomPacketPayload {
    public static final Type<BridgePayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("htziajade", "data"));

    public static final StreamCodec<FriendlyByteBuf, BridgePayload> CODEC = StreamCodec.of(
            (buf, payload) -> buf.writeBytes(payload.data()),
            buf -> {
                byte[] data = new byte[buf.readableBytes()];
                buf.readBytes(data);
                return new BridgePayload(data);
            });

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
