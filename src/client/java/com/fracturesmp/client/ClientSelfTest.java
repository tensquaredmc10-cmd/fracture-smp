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
            "{\"name\":\"Riven\",\"skin\":\"hero\",\"color\":11141290,\"lines\":[\"I'm what you'd be without anyone.\"],\"choices\":[\"Fight.\",\"Lower your weapon.\"],\"canChoose\":true}"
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

    private static final float[][] ANGLES = {{0, 0}, {0, 45}, {0, 90}, {0, 135}, {0, 180}, {0, 225}, {0, 270}, {0, 315}, {-60, 20}, {60, 20}};

    public static void register() {
        if (!Boolean.getBoolean("fracture.clienttest")) return;
        ClientTickEvents.END_CLIENT_TICK.register(ClientSelfTest::tick);
    }

    private static void tick(MinecraftClient mc) {
        ticks++;
        if (ticks == 190) ScreenshotRecorder.saveScreenshot(mc.runDirectory, "title_screen.png", mc.getFramebuffer(), msg -> {});
        if (ticks < 200) return; // let the title screen settle
        int t = ticks - 200;
        int scene = t / 80;
        if (scene >= SCENES.length) {
            int p = t - SCENES.length * 80;
            int idx = p / 20;
            if (idx < ANGLES.length) {
                if (p % 20 == 0) mc.setScreen(new PanoramaShot(ANGLES[idx][0], ANGLES[idx][1]));
                if (p % 20 == 15) ScreenshotRecorder.saveScreenshot(mc.runDirectory, "panorama_" + idx + ".png", mc.getFramebuffer(), msg -> {});
            } else if (p == ANGLES.length * 20 + 10) mc.scheduleStop();
            return;
        }
        if (t % 80 == 0) mc.setScreen(new DialogueScreen(SCENES[scene]));
        if (t % 80 == 70) {
            String name = "dialogue_" + (++shot) + ".png";
            ScreenshotRecorder.saveScreenshot(mc.runDirectory, name, mc.getFramebuffer(), msg -> {});
        }
    }
}
