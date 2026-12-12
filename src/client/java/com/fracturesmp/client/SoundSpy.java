package com.fracturesmp.client;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** "/fracturesounds" shows every sound the game played in the last few seconds (name, category, how many times). */
public final class SoundSpy {
    private SoundSpy() {}

    static boolean on = false;
    private record Hit(String id, String cat, long at) {}
    private static final List<Hit> hits = new ArrayList<>();

    public static void heard(SoundInstance s) {
        if (!on) return;
        try {
            String id = s.getId().toString();
            String cat = s.getCategory().getName();
            synchronized (hits) {
                hits.add(new Hit(id, cat, System.currentTimeMillis()));
                if (hits.size() > 2000) hits.remove(0);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void register() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> dispatcher.register(
                ClientCommandManager.literal("fracturesounds").executes(ctx -> {
                    on = !on;
                    synchronized (hits) {
                        hits.clear();
                    }
                    ctx.getSource().sendFeedback(Text.literal(on ? "Sound detector ON: every sound from the last 6 seconds is listed top-right. Run /fracturesounds again to turn it off." : "Sound detector OFF."));
                    return 1;
                })));
    }

    public static void render(DrawContext ctx) {
        if (!on) return;
        long now = System.currentTimeMillis();
        Map<String, Integer> counts = new LinkedHashMap<>();
        synchronized (hits) {
            hits.removeIf(h -> now - h.at() > 6000);
            for (Hit h : hits) counts.merge(h.cat() + "  " + h.id(), 1, Integer::sum);
        }
        var tr = MinecraftClient.getInstance().textRenderer;
        int W = ctx.getScaledWindowWidth();
        List<Map.Entry<String, Integer>> list = new ArrayList<>(counts.entrySet());
        list.sort((a, b) -> b.getValue() - a.getValue());
        int y = 4;
        String title = "Sounds in the last 6 s (" + hits.size() + ")";
        ctx.fill(W - 4 - Math.max(160, tr.getWidth(title)) - 4, 2, W - 2, 14, 0xAA000000);
        ctx.drawTextWithShadow(tr, Text.literal(title), W - 4 - tr.getWidth(title), y, 0xFFFFD27A);
        y += 12;
        for (int i = 0; i < list.size() && i < 14; i++) {
            String line = list.get(i).getValue() + "x  " + list.get(i).getKey();
            int w = tr.getWidth(line);
            ctx.fill(W - 8 - w, y - 2, W - 2, y + 10, 0xAA000000);
            ctx.drawTextWithShadow(tr, Text.literal(line), W - 4 - w, y, list.get(i).getKey().startsWith("hostile") ? 0xFFFF6E6E : 0xFFE8E8E8);
            y += 11;
        }
    }
}
