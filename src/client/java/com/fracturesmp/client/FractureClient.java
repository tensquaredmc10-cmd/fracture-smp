package com.fracturesmp.client;

import com.fracturesmp.entity.ModEntities;
import com.fracturesmp.net.DialoguePayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;

public class FractureClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(ModEntities.FIGHTER, FighterRenderer::new);
        ClientSelfTest.register();
        EntityRendererRegistry.register(ModEntities.CAMERA, net.minecraft.client.render.entity.EmptyEntityRenderer::new);
        ClientPlayNetworking.registerGlobalReceiver(com.fracturesmp.net.CinemaPayload.ID, (payload, context) ->
                context.client().execute(() -> CinemaOverlay.set(payload.on() == 1, payload.subtitle())));
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(com.fracturesmp.FractureMod.id("cinema"), (ctx, tick) -> CinemaOverlay.render(ctx));
        ClientPlayNetworking.registerGlobalReceiver(com.fracturesmp.net.TradePayload.ID, (payload, context) ->
                context.client().execute(() -> context.client().setScreen(new TradeScreen(payload))));
        VoiceInput.register();
        VoiceHud.register();
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(VoiceHud::tick);
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(com.fracturesmp.FractureMod.id("voice"), (ctx, tick) -> VoiceHud.render(ctx));
        ClientPlayNetworking.registerGlobalReceiver(DialoguePayload.ID, (payload, context) ->
                context.client().execute(() -> context.client().setScreen(new DialogueScreen(payload.json()))));
    }
}
