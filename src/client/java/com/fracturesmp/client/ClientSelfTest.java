package com.fracturesmp.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.ScreenshotRecorder;

/** CI only (-Dfracture.clienttest=true): opens dialogue boxes on the title screen, screenshots them, quits. */
public final class ClientSelfTest {
    private ClientSelfTest() {}

    private static int ticks = 0;
    private static int shot = 0;

    private static final String[] SCENES = {
            "{\"name\":\"Kael\",\"skin\":\"fracture:kael\",\"color\":16755200,\"lines\":[\"Hey. New face. First day? Don't trust anyone in blue. Including me, I guess.\"],\"choices\":[\"Thanks, Kael. I owe you.\",\"I work alone.\"],\"canChoose\":true}",
            "{\"name\":\"Inquisitor Silas\",\"skin\":\"fracture:silas\",\"color\":170,\"lines\":[\"Wait! WAIT! I am not the Puppeteer! I've been HUNTING him!\"],\"choices\":[\"I believe you, Silas.\",\"Liar. End of the line.\",\"Lock him up until I'm sure.\"],\"canChoose\":true}",
            "{\"name\":\"Queen Sola\",\"skin\":\"fracture:sola\",\"color\":16777045,\"lines\":[\"Don't listen to the brute. Sunreach pays better than Ironvale bleeds.\"],\"choices\":[],\"canChoose\":true}",
            "{\"name\":\"Nobody\",\"skin\":\"fracture:mara\",\"color\":5592405,\"lines\":[\"You found me. Nobody ever finds me. My name is Mara. I survived Reset #4.\"],\"choices\":[],\"canChoose\":false}",
            "{\"name\":\"Riven\",\"skin\":\"hero\",\"color\":11141290,\"lines\":[\"I'm what you'd be without anyone.\"],\"choices\":[\"Fight.\",\"Lower your weapon.\",\"Walk away and never come back.\",\"Ask him what he remembers.\",\"Offer him a place beside you.\",\"Say nothing.\",\"Draw the blade halfway.\",\"Laugh.\"],\"canChoose\":true}"
    };

    /** Renders the title panorama at a fixed angle so CI can check the cube faces line up. */
    static class PanoramaShot extends net.minecraft.client.gui.screen.Screen {
        private static final net.minecraft.client.gui.CubeMapRenderer CUBE =
                new net.minecraft.client.gui.CubeMapRenderer(net.minecraft.util.Identifier.ofVanilla("textures/gui/title/background/panorama"));
        final float pitch, yaw;

        PanoramaShot(float pitch, float yaw) {
            super(net.minecraft.text.Text.empty());
            this.pitch = pitch;
            this.yaw = yaw;
        }

        @Override
        public void render(net.minecraft.client.gui.DrawContext context, int mouseX, int mouseY, float delta) {
            CUBE.draw(net.minecraft.client.MinecraftClient.getInstance(), pitch, yaw, 1f);
        }

        @Override
        public void renderBackground(net.minecraft.client.gui.DrawContext context, int mouseX, int mouseY, float delta) {}
    }

    private static final float[][] ANGLES = {};
    private static boolean voiceSaved = false;

    public static void register() {
        if (!Boolean.getBoolean("fracture.clienttest")) return;
        ClientTickEvents.END_CLIENT_TICK.register(ClientSelfTest::tick);
    }

    private static volatile String voice = null;

    static TradeScreen sampleTrade() {
        java.util.List<net.minecraft.item.ItemStack> a = new java.util.ArrayList<>(), b = new java.util.ArrayList<>(), r = new java.util.ArrayList<>();
        Object[][] rows = {
                {net.minecraft.item.Items.EMERALD, 12, null, 0, net.minecraft.item.Items.DIAMOND_SWORD, 1},
                {net.minecraft.item.Items.EMERALD, 64, net.minecraft.item.Items.DIAMOND, 4, net.minecraft.item.Items.TNT_MINECART, 4},
                {net.minecraft.item.Items.EMERALD, 48, net.minecraft.item.Items.DIAMOND, 2, net.minecraft.item.Items.FIREWORK_ROCKET, 8},
                {net.minecraft.item.Items.EMERALD, 6, null, 0, net.minecraft.item.Items.GOLDEN_APPLE, 1},
                {net.minecraft.item.Items.IRON_SWORD, 1, null, 0, net.minecraft.item.Items.IRON_INGOT, 1},
                {net.minecraft.item.Items.IRON_INGOT, 16, null, 0, net.minecraft.item.Items.DIAMOND, 1},
        };
        for (Object[] row : rows) {
            a.add(new net.minecraft.item.ItemStack((net.minecraft.item.Item) row[0], (int) row[1]));
            b.add(row[2] == null ? net.minecraft.item.ItemStack.EMPTY : new net.minecraft.item.ItemStack((net.minecraft.item.Item) row[2], (int) row[3]));
            r.add(new net.minecraft.item.ItemStack((net.minecraft.item.Item) row[4], (int) row[5]));
        }
        return new TradeScreen(new com.fracturesmp.net.TradePayload("{\"entity\":0,\"name\":\"Rook\",\"skin\":\"fracture:kael\",\"color\":11141120,\"role\":\"Arms Dealer\"}", a, b, r));
    }

    private static void tick(MinecraftClient mc) {
        ticks++;
        if (ticks == 5) voice = "removed";
        if (ticks == 180) ScreenshotRecorder.saveScreenshot(mc.runDirectory, "title_screen.png", mc.getFramebuffer(), msg -> {});
        if (ticks < 200) return; // let the title screen settle
        int t = ticks - 200;
        int scene = t / 80;
        if (scene == SCENES.length) {
            int p = t - SCENES.length * 80;
            if (p == 0) mc.setScreen(sampleTrade());
            if (p == 30) ScreenshotRecorder.saveScreenshot(mc.runDirectory, "trade.png", mc.getFramebuffer(), msg -> {});
            return;
        }
        if (scene > SCENES.length) {
            int p = t - (SCENES.length + 1) * 80;
            if (voice == null && p < 3000) return; // wait for the speech model test
            if (p >= 0 && voice != null && !voiceSaved) {
                voiceSaved = true;
                try {
                    java.nio.file.Path dir = mc.runDirectory.toPath().resolve("screenshots");
                    java.nio.file.Files.createDirectories(dir);
                    java.nio.file.Files.writeString(dir.resolve("voice.txt"), voice);
                } catch (Exception ignored) {
                }
                com.fracturesmp.FractureMod.LOG.info("Voice self-test: {}", voice);
            }
            int idx = p / 20;
            if (idx < ANGLES.length) {
                if (p % 20 == 0) mc.setScreen(new PanoramaShot(ANGLES[idx][0], ANGLES[idx][1]));
                if (p % 20 == 15) ScreenshotRecorder.saveScreenshot(mc.runDirectory, "panorama_" + idx + ".png", mc.getFramebuffer(), msg -> {});
            } else if (p >= ANGLES.length * 20 + 10) mc.scheduleStop();
            return;
        }
        if (t % 80 == 0) mc.setScreen(new DialogueScreen(SCENES[scene]));
        if (t % 80 == 70) {
            String name = "dialogue_" + (++shot) + ".png";
            ScreenshotRecorder.saveScreenshot(mc.runDirectory, name, mc.getFramebuffer(), msg -> {});
        }
    }
}
