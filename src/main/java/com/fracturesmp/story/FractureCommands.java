package com.fracturesmp.story;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

public final class FractureCommands {
    private FractureCommands() {}

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> dispatcher.register(
                CommandManager.literal("rank").executes(ctx -> {
                    var p = ctx.getSource().getPlayerOrThrow();
                    p.sendMessage(net.minecraft.text.Text.literal("Your rank: " + Ranks.describe(StoryState.get(ctx.getSource().getServer()), p))
                            .formatted(net.minecraft.util.Formatting.GOLD), false);
                    return 1;
                })));
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> dispatcher.register(
                CommandManager.literal("forge").executes(ctx -> {
                    ForgeSmith.travel(ctx.getSource().getPlayerOrThrow());
                    return 1;
                })));
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> dispatcher.register(
                CommandManager.literal("quests")
                        .executes(ctx -> {
                            com.fracturesmp.quest.SideQuests.list(ctx.getSource().getPlayerOrThrow());
                            return 1;
                        })
                        .then(CommandManager.literal("abandon").then(CommandManager.argument("n", IntegerArgumentType.integer(1, 9)).executes(ctx -> {
                            com.fracturesmp.quest.SideQuests.abandon(ctx.getSource().getServer(), ctx.getSource().getPlayerOrThrow(), IntegerArgumentType.getInteger(ctx, "n") - 1);
                            return 1;
                        })))));
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> dispatcher.register(
                CommandManager.literal("fracture")
                        .then(CommandManager.literal("start").executes(ctx -> {
                            ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
                            StoryState s = StoryState.get(ctx.getSource().getServer());
                            if (s.started && !s.finished) {
                                ctx.getSource().sendError(Text.literal("The story is already running. Ops can use /fracture reset."));
                                return 0;
                            }
                            StoryDirector.start(ctx.getSource().getServer(), p);
                            return 1;
                        }))
                        .then(CommandManager.literal("status").executes(ctx -> status(ctx.getSource())))
                        .then(CommandManager.literal("dialogue").executes(ctx -> {
                            StoryDirector.resendDialogue();
                            return 1;
                        }))
                        .then(CommandManager.literal("choose").then(CommandManager.argument("n", IntegerArgumentType.integer(1, 9)).executes(ctx -> {
                            StoryDirector.onChoice(ctx.getSource().getPlayerOrThrow(), IntegerArgumentType.getInteger(ctx, "n") - 1);
                            return 1;
                        })))
                        .then(CommandManager.literal("echo").executes(ctx -> {
                            StoryState s = StoryState.get(ctx.getSource().getServer());
                            if (s.started && !s.finished) {
                                ctx.getSource().sendError(Text.literal("Your story isn't over yet."));
                                return 0;
                            }
                            s.clear();
                            ctx.getSource().sendFeedback(() -> Text.literal("You wake again. Run /fracture start to begin a new life (use a fresh world for the full experience).").formatted(Formatting.DARK_PURPLE), true);
                            return 1;
                        }))
                        .then(CommandManager.literal("skip").requires(CommandManager.requirePermissionLevel(CommandManager.GAMEMASTERS_CHECK)).executes(ctx -> {
                            StoryDirector.skipStep(ctx.getSource().getServer());
                            ctx.getSource().sendFeedback(() -> Text.literal("Skipped a story step."), true);
                            return 1;
                        }))
                        .then(CommandManager.literal("arc").requires(CommandManager.requirePermissionLevel(CommandManager.GAMEMASTERS_CHECK))
                                .then(CommandManager.argument("n", IntegerArgumentType.integer(1, 13)).executes(ctx -> {
                                    int n = IntegerArgumentType.getInteger(ctx, "n");
                                    StoryDirector.jumpToArc(ctx.getSource().getServer(), n);
                                    ctx.getSource().sendFeedback(() -> Text.literal("Jumped to Arc " + n + "."), true);
                                    return 1;
                                })))
                        .then(CommandManager.literal("war").requires(CommandManager.requirePermissionLevel(CommandManager.GAMEMASTERS_CHECK)).executes(ctx -> {
                            StoryState st = StoryState.get(ctx.getSource().getServer());
                            if (!st.flags.contains("_godfight_done")) {
                                ctx.getSource().sendError(Text.literal("Finish the story first: the Last War is its finale."));
                                return 0;
                            }
                            WarFight.replay(ctx.getSource().getServer(), ctx.getSource().getPlayerOrThrow());
                            ctx.getSource().sendFeedback(() -> Text.literal("The Forge remembers the Last War..."), true);
                            return 1;
                        }))
                        .then(CommandManager.literal("reset").requires(CommandManager.requirePermissionLevel(CommandManager.GAMEMASTERS_CHECK)).executes(ctx -> {
                            StoryState.get(ctx.getSource().getServer()).clear();
                            ctx.getSource().sendFeedback(() -> Text.literal("Story reset."), true);
                            return 1;
                        }))));
    }

    private static int status(ServerCommandSource src) {
        StoryState s = StoryState.get(src.getServer());
        if (!s.started) {
            src.sendFeedback(() -> Text.literal("No story running. Use /fracture start.").formatted(Formatting.GRAY), false);
            return 1;
        }
        String[] lines = {
                "Arc " + s.arc + " / " + StoryData.ARC_COUNT + (s.finished ? "  (ended: " + s.ending + ")" : ""),
                "Fear " + s.fear + "   Renown " + s.renown + "   Crown " + s.crown,
                "Named kills: " + s.namedKills + "   Dead: " + String.join(", ", s.dead),
                "Lore pages " + s.count("page_") + "/13   Vault keys " + s.count("key_") + "/5   Secrets " + s.count("secret_"),
                "Trust: " + s.trust
        };
        for (String l : lines) src.sendFeedback(() -> Text.literal(l).formatted(Formatting.GOLD), false);
        return 1;
    }
}
