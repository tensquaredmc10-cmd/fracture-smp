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
        ClientPlayNetworking.registerGlobalReceiver(DialoguePayload.ID, (payload, context) ->
                context.client().execute(() -> context.client().setScreen(new DialogueScreen(payload.json()))));
    }
}
