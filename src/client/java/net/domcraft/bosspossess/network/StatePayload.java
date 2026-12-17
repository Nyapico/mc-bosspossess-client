package net.domcraft.bosspossess.network;

import java.nio.charset.StandardCharsets;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record StatePayload(String json) implements CustomPacketPayload {
    public static final Type<StatePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath("bosspossess", "state"));

    // Bukkit のプラグインメッセージと共通の形式。文字列の長さは前置きしない。
    public static final StreamCodec<RegistryFriendlyByteBuf, StatePayload> CODEC = StreamCodec.of(
            (buffer, payload) -> buffer.writeBytes(payload.json().getBytes(StandardCharsets.UTF_8)),
            buffer -> new StatePayload(buffer.readCharSequence(
                    buffer.readableBytes(), StandardCharsets.UTF_8).toString()));

    @Override
    public Type<StatePayload> type() {
        return TYPE;
    }
}
