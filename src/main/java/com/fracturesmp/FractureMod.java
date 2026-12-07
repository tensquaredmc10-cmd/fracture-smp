package com.fracturesmp;

import com.fracturesmp.entity.ModEntities;
import com.fracturesmp.item.ModItems;
import com.fracturesmp.net.ChoicePayload;
import com.fracturesmp.net.DialoguePayload;
import com.fracturesmp.story.FractureCommands;
import com.fracturesmp.story.StoryData;
import com.fracturesmp.story.StoryDirector;
import com.fracturesmp.story.StoryEvents;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class FractureMod implements ModInitializer {
    public static final String MOD_ID = "fracture";
    public static final Logger LOG = LoggerFactory.getLogger("Fracture SMP");

    public static Identifier id(String path) {
        return Identifier.of(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        ModEntities.register();
        ModItems.register();

        PayloadTypeRegistry.playS2C().register(DialoguePayload.ID, DialoguePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(com.fracturesmp.net.CinemaPayload.ID, com.fracturesmp.net.CinemaPayload.CODEC);
        com.fracturesmp.story.Cinema.register();
        com.fracturesmp.story.WorldEvents.register();
        com.fracturesmp.story.GodFight.register();
        com.fracturesmp.story.ForgeSmith.register();
        com.fracturesmp.entity.BotChat.register();
        PayloadTypeRegistry.playC2S().register(ChoicePayload.ID, ChoicePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(com.fracturesmp.net.TradePayload.ID, com.fracturesmp.net.TradePayload.CODEC);
        PayloadTypeRegistry.playC2S().register(com.fracturesmp.net.TradeBuyPayload.ID, com.fracturesmp.net.TradeBuyPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(com.fracturesmp.net.VoicePayload.ID, com.fracturesmp.net.VoicePayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(com.fracturesmp.net.TradeBuyPayload.ID, (payload, context) ->
                context.server().execute(() -> com.fracturesmp.shop.TradeService.buy(context.player(), payload)));
        ServerPlayNetworking.registerGlobalReceiver(com.fracturesmp.net.VoicePayload.ID, (payload, context) ->
                context.server().execute(() -> com.fracturesmp.entity.BotChat.heard(context.player(), payload.text(), true)));
        ServerPlayNetworking.registerGlobalReceiver(ChoicePayload.ID, (payload, context) ->
                context.server().execute(() -> StoryDirector.onChoice(context.player(), payload.index())));

        StoryData.load();
        com.fracturesmp.quest.SideQuests.load();
        FractureConfig.load();
        FractureCommands.register();
        StoryEvents.register();
        com.fracturesmp.world.MobLimiter.register();
        com.fracturesmp.test.SelfTest.register();
        LOG.info("Untraceable SMP loaded: {} arcs, {} side quests", StoryData.arcCount(), com.fracturesmp.quest.SideQuests.count());
    }
}
