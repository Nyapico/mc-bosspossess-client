package net.domcraft.bosspossess.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record SkillPayload(int index) implements CustomPacketPayload {
    public static final Type<SkillPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath("bosspossess", "skill"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SkillPayload> CODEC = StreamCodec.of(
            (buffer, payload) -> buffer.writeByte(payload.index()),
            buffer -> new SkillPayload(buffer.readUnsignedByte()));

    public SkillPayload {
        if (index < 1 || index > 32) {
            throw new IllegalArgumentException("スキル番号は 1〜32 で指定してください。");
        }
    }

    @Override
    public Type<SkillPayload> type() {
        return TYPE;
    }
}
