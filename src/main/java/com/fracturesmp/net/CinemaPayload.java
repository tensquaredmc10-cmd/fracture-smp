package com.fracturesmp.net;

import com.fracturesmp.FractureMod;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;

/** Server -> client: cutscene letterbox on/off (on = 1) and the subtitle shown in the lower bar. */
public record CinemaPayload(int on, String subtitle) implements CustomPayload {
    public static final CustomPayload.Id<CinemaPayload> ID = new CustomPayload.Id<>(FractureMod.id("cinema"));
    public static final PacketCodec<RegistryByteBuf, CinemaPayload> CODEC =
            PacketCodec.tuple(PacketCodecs.INTEGER, CinemaPayload::on, PacketCodecs.STRING, CinemaPayload::subtitle, CinemaPayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
