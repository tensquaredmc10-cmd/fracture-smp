package com.fracturesmp.net;

import com.fracturesmp.FractureMod;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;

/** Client -> server: what the player just said out loud (transcribed on their own PC). */
public record VoicePayload(String text, String lang) implements CustomPayload {
    public static final CustomPayload.Id<VoicePayload> ID = new CustomPayload.Id<>(FractureMod.id("voice"));
    public static final PacketCodec<RegistryByteBuf, VoicePayload> CODEC = PacketCodec.tuple(PacketCodecs.STRING, VoicePayload::text, PacketCodecs.STRING, VoicePayload::lang, VoicePayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
