package com.fracturesmp.net;

import com.fracturesmp.FractureMod;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;

/** Server -> client: open the dialogue box. The body is a small JSON document. */
public record DialoguePayload(String json) implements CustomPayload {
    public static final CustomPayload.Id<DialoguePayload> ID = new CustomPayload.Id<>(FractureMod.id("dialogue"));
    public static final PacketCodec<RegistryByteBuf, DialoguePayload> CODEC =
            PacketCodec.tuple(PacketCodecs.STRING, DialoguePayload::json, DialoguePayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
