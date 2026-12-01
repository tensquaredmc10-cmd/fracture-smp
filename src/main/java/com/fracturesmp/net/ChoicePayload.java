package com.fracturesmp.net;

import com.fracturesmp.FractureMod;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;

/** Client -> server: the player picked a dialogue choice (-1 = "continue", no choices). */
public record ChoicePayload(int index) implements CustomPayload {
    public static final CustomPayload.Id<ChoicePayload> ID = new CustomPayload.Id<>(FractureMod.id("choice"));
    public static final PacketCodec<RegistryByteBuf, ChoicePayload> CODEC =
            PacketCodec.tuple(PacketCodecs.INTEGER, ChoicePayload::index, ChoicePayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
