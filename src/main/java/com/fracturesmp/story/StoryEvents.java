package com.fracturesmp.story;

import com.fracturesmp.compat.NbtX;
import com.fracturesmp.entity.FighterEntity;
import com.fracturesmp.item.BreachRigItem;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.ActionResult;
import net.minecraft.world.GameMode;

public final class StoryEvents {
    private StoryEvents() {}

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(StoryDirector::tick);

        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity.getEntityWorld().getServer() == null) return;
            if (entity instanceof FighterEntity f) {
<<<<<<< HEAD
                Ranks.onKill(entity.getEntityWorld().getServer(), f, source.getAttacker());
                StoryDirector.onFighterDeath(entity.getEntityWorld().getServer(), f, source.getAttacker());
=======
                Ranks.onKill(entity.getServer(), f, source.getAttacker());
                f.dropBattleLoot();
                StoryDirector.onFighterDeath(entity.getServer(), f, source.getAttacker());
>>>>>>> f899163 (Bots drop loot on death (balanced by default; botDrops=full|none in config))
                return;
            }
            if (entity instanceof ServerPlayerEntity p) {
                StoryState s = StoryState.get(p.getEntityWorld().getServer());
                if (!s.started || s.finished) return;
                if (!com.fracturesmp.FractureConfig.oneLife) {
                    p.getEntityWorld().getServer().getPlayerManager().broadcast(Text.literal("Practice mode: death doesn't end the story (oneLife=false in config/fracture.properties).").formatted(Formatting.GRAY), false);
                    return;
                }
                s.fallenPlayers.add(p.getUuid());
                s.markDirty();
                if (p.getUuid().equals(s.hero)) Endings.run(p.getEntityWorld().getServer(), s, "fallen");
                else p.getEntityWorld().getServer().getPlayerManager().broadcast(p.getDisplayName().copy().append(Text.literal(" has fallen. One life.").formatted(Formatting.DARK_RED)), false);
            }
        });

        // One life: anyone who died during the story comes back as a spectator.
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            StoryState s = StoryState.get(newPlayer.getEntityWorld().getServer());
            if (s.fallenPlayers.contains(newPlayer.getUuid()) && (s.started || "fallen".equals(s.ending))) newPlayer.changeGameMode(GameMode.SPECTATOR);
        });

        // Safe landing after a Breach Rig launch.
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (entity instanceof ServerPlayerEntity p && source.isOf(DamageTypes.FALL) && BreachRigItem.SAFE_LANDING.remove(p.getUuid())) return false;
            return true;
        });

        // Habits the fighters learn from.
        UseItemCallback.EVENT.register((player, world, hand) -> {
            if (!world.isClient() && player.getStackInHand(hand).isOf(Items.ENDER_PEARL) && player.getEntityWorld().getServer() != null) {
                StoryState s = StoryState.get(player.getEntityWorld().getServer());
                if (s.started && !s.finished) s.habit("pearl");
            }
            return ActionResult.PASS;
        });

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> com.fracturesmp.quest.SideQuests.removeBar(handler.getPlayer().getUuid()));

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            StoryState s = StoryState.get(server);
            Ranks.apply(server, handler.getPlayer());
            if (s.started && !s.finished && handler.getPlayer().getUuid().equals(s.hero)) StoryDirector.resendDialogue();
            if (!s.started) {
                handler.getPlayer().sendMessage(Text.literal("Welcome to Untraceable. Your story begins in a few seconds...").formatted(Formatting.GOLD), false);
                handler.getPlayer().sendMessage(Text.literal("[Untraceable] Every fighter on this server is ranked, from LT5 (nobody) to HT1 (legend). You are unranked.").formatted(Formatting.DARK_RED), false);
                StoryDirector.queueAutoStart(handler.getPlayer());
            }
        });
    }
}
