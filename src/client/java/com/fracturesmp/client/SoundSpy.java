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
    /** Every sound started while the detector is on, so we can show which ones are STILL playing (long or looping sounds). */
    private static final java.util.Map<SoundInstance, Long> live = new java.util.WeakHashMap<>();

    private static java.io.BufferedWriter log;
    private static long started;
    public static int total = 0;

    public static void heard(SoundInstance s) {
        if (!on) return;
        try {
            String id = s.getId().toString();
            String cat = s.getCategory().getName();
            long now = System.currentTimeMillis();
            total++;
            synchronized (hits) {
                hits.add(new Hit(id, cat, now));
                if (hits.size() > 2000) hits.remove(0);
            }
            synchronized (live) {
                live.put(s, now);
            }
            if (log != null) {
                log.write(String.format("%8.2fs  %-8s %s  at %.1f %.1f %.1f%n", (now - started) / 1000.0, cat, id, s.getX(), s.getY(), s.getZ()));
                if (total % 20 == 0) log.flush();
            }
        } catch (Throwable ignored) {
        }
    }

    /** Switches the detector on/off. While on, every sound also goes into logs/fracture-sounds.txt. */
    public static String toggle() {
        on = !on;
        synchronized (hits) {
            hits.clear();
        }
        synchronized (live) {
            live.clear();
        }
        try {
            if (on) {
                java.nio.file.Path f = MinecraftClient.getInstance().runDirectory.toPath().resolve("logs").resolve("fracture-sounds.txt");
                java.nio.file.Files.createDirectories(f.getParent());
                log = java.nio.file.Files.newBufferedWriter(f);
                started = System.currentTimeMillis();
                total = 0;
                log.write("Untraceable sound detector. Seconds since start, category, sound, position.\n");
                return "Sound detector ON. Every sound is listed top-right and saved to logs/fracture-sounds.txt. Press F7 (or /fracturesounds) again to stop.";
            } else if (log != null) {
                log.flush();
                log.close();
                log = null;
            }
        } catch (Exception e) {
            return "Sound detector " + (on ? "ON" : "OFF") + " (couldn't write the log file: " + e.getMessage() + ")";
        }
        return "Sound detector OFF. The list is saved in your Minecraft folder: logs/fracture-sounds.txt (" + total + " sounds).";
    }

    public static net.minecraft.client.option.KeyBinding KEY;

    public static void tick(MinecraftClient mc) {
        while (KEY != null && KEY.wasPressed()) {
            String msg = toggle();
            if (mc.player != null) mc.player.sendMessage(Text.literal(msg), false);
            else com.fracturesmp.FractureMod.LOG.info(msg);
        }
    }

    /** CI: does the hook actually see sounds on this Minecraft version? */
    public static String selfTest() {
        boolean was = on;
        on = true;
        int before = total;
        UiKit.playClick(1f);
        int after = total;
        on = was;
        return after > before ? "soundspy=ok" : "soundspy=NOT HOOKED";
    }

    public static void register() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> dispatcher.register(
                ClientCommandManager.literal("fracturesounds").executes(ctx -> {
                    ctx.getSource().sendFeedback(Text.literal(toggle()));
                    return 1;
                })));
        KEY = net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.registerKeyBinding(new net.minecraft.client.option.KeyBinding("key.fracture.soundspy", net.minecraft.client.util.InputUtil.Type.KEYSYM, org.lwjgl.glfw.GLFW.GLFW_KEY_F7, net.minecraft.client.option.KeyBinding.Category.create(com.fracturesmp.FractureMod.id("main"))));
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(SoundSpy::tick);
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
        // sounds still playing right now, however long ago they started
        Map<String, long[]> playing = new LinkedHashMap<>();
        var sm = MinecraftClient.getInstance().getSoundManager();
        synchronized (live) {
            live.entrySet().removeIf(e -> !sm.isPlaying(e.getKey()));
            for (var e : live.entrySet()) {
                String k;
                try {
                    k = e.getKey().getCategory().getName() + "  " + e.getKey().getId();
                } catch (Throwable t) {
                    continue;
                }
                long[] v = playing.computeIfAbsent(k, x -> new long[2]);
                v[0]++;
                v[1] = Math.max(v[1], now - e.getValue());
            }
        }
        y += 4;
        String head = "Playing now (" + playing.size() + ")";
        ctx.fill(W - 8 - tr.getWidth(head), y - 2, W - 2, y + 10, 0xAA000000);
        ctx.drawTextWithShadow(tr, Text.literal(head), W - 4 - tr.getWidth(head), y, 0xFF7AD2FF);
        y += 12;
        List<Map.Entry<String, long[]>> pl = new ArrayList<>(playing.entrySet());
        pl.sort((a2, b2) -> Long.compare(b2.getValue()[1], a2.getValue()[1]));
        for (int i = 0; i < pl.size() && i < 10; i++) {
            String line = pl.get(i).getValue()[0] + "x  " + pl.get(i).getKey() + "  (" + (pl.get(i).getValue()[1] / 1000) + "s)";
            int w = tr.getWidth(line);
            ctx.fill(W - 8 - w, y - 2, W - 2, y + 10, 0xAA000000);
            ctx.drawTextWithShadow(tr, Text.literal(line), W - 4 - w, y, pl.get(i).getKey().startsWith("hostile") ? 0xFFFF6E6E : 0xFFE8E8E8);
            y += 11;
        }
    }
}
