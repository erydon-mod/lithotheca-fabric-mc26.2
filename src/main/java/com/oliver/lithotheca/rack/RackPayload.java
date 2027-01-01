package com.oliver.lithotheca.rack;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

// Fabric schedules handlers on the game thread. Keep only the bounded payload bytes
// across the handoff, never a slice of Netty's pooled input.
public record RackPayload(Type<RackPayload> channel, byte[] bytes) implements CustomPacketPayload {
    public static Type<RackPayload> register(Identifier id, boolean snapshot) {
        Type<RackPayload> channel = new Type<>(id);
        var registry = snapshot ? PayloadTypeRegistry.clientboundPlay() : PayloadTypeRegistry.serverboundPlay();
        int limit = snapshot ? 1_048_576 : 32_767;
        StreamCodec<RegistryFriendlyByteBuf, RackPayload> codec = StreamCodec.ofMember(RackPayload::write, input -> {
            if (input.readableBytes() > limit) throw new IllegalArgumentException("Oversized rack message");
            return copy(id, input);
        });
        registry.register(channel, codec);
        return channel;
    }

    public static RackPayload copy(Identifier id, RegistryFriendlyByteBuf input) {
        byte[] bytes = new byte[input.readableBytes()];
        input.readBytes(bytes);
        return new RackPayload(new Type<>(id), bytes);
    }

    private void write(RegistryFriendlyByteBuf out) {
        out.writeBytes(bytes);
    }

    @Override public Type<RackPayload> type() {
        return channel;
    }
}
