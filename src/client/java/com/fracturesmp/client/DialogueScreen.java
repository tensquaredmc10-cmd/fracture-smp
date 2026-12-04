package com.fracturesmp.client;

import com.fracturesmp.net.ChoicePayload;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.OrderedText;
import net.minecraft.text.StringVisitable;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/** Text box with a portrait, typed-out lines and choice buttons. */
public class DialogueScreen extends Screen {
    private final String name;
    private final Identifier skin;
    private final int color;
    private final List<String> lines = new ArrayList<>();
    private final List<String> choices = new ArrayList<>();
    private final boolean canChoose;
    private final int offset;
    private int line = 0;
    private float shown = 0;
    private boolean buttonsUp = false;
    private boolean answered = false;

    public DialogueScreen(String json) {
        super(Text.literal("Dialogue"));
        JsonObject o = JsonParser.parseString(json).getAsJsonObject();
        this.name = o.get("name").getAsString();
        this.skin = FighterRenderer.skinTexture(o.get("skin").getAsString());
        int nc = o.get("color").getAsInt();
        int r = (nc >> 16) & 255, g = (nc >> 8) & 255, b = nc & 255;
        if (r * 0.3 + g * 0.59 + b * 0.11 < 110) { // too dark to read on the box: lift toward white
            r = r + (255 - r) / 2; g = g + (255 - g) / 2; b = b + (255 - b) / 2;
        }
        this.color = (r << 16) | (g << 8) | b;
        JsonArray l = o.getAsJsonArray("lines");
        for (int i = 0; i < l.size(); i++) lines.add(l.get(i).getAsString());
        if (lines.isEmpty()) lines.add("...");
        JsonArray c = o.getAsJsonArray("choices");
        for (int i = 0; i < c.size(); i++) choices.add(c.get(i).getAsString());
        this.canChoose = o.get("canChoose").getAsBoolean();
        this.offset = o.has("offset") ? o.get("offset").getAsInt() : 0;
    }

    private int boxX() { return 20; }
    private int boxW() { return this.width - 40; }
    private int boxH() { return 88; }
    private int boxY() { return this.height - boxH() - 16; }

    private boolean lineDone() {
        return shown >= lines.get(line).length();
    }

    private boolean atEnd() {
        return line >= lines.size() - 1 && lineDone();
    }

    @Override
    public void tick() {
        super.tick();
        if (!lineDone()) shown += 2.0F;
        if (atEnd() && !buttonsUp && !choices.isEmpty()) showChoices();
    }

    private void showChoices() {
        buttonsUp = true;
        int bw = Math.min(320, boxW() - 40);
        int x = (this.width - bw) / 2;
        int y = boxY() - 8 - choices.size() * 24;
        for (int i = 0; i < choices.size(); i++) {
            final int idx = i;
            ButtonWidget b = ButtonWidget.builder(Text.literal((i + 1) + ". " + choices.get(i)), btn -> choose(idx))
                    .dimensions(x, y + i * 24, bw, 20).build();
            b.active = canChoose;
            this.addDrawableChild(b);
        }
    }

    private void choose(int idx) {
        if (answered || !canChoose) return;
        answered = true;
        ClientPlayNetworking.send(new ChoicePayload(offset + idx));
        this.close();
    }

    private void advance() {
        if (!lineDone()) {
            shown = lines.get(line).length();
            return;
        }
        if (line < lines.size() - 1) {
            line++;
            shown = 0;
            return;
        }
        if (choices.isEmpty()) {
            if (canChoose && !answered) {
                answered = true;
                ClientPlayNetworking.send(new ChoicePayload(offset - 1));
            }
            this.close();
        }
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubled) {
        if (super.mouseClicked(click, doubled)) return true;
        advance();
        return true;
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyInput input) {
        int keyCode = input.key();
        if (keyCode == GLFW.GLFW_KEY_SPACE || keyCode == GLFW.GLFW_KEY_ENTER) {
            advance();
            return true;
        }
        if (buttonsUp && canChoose && keyCode >= GLFW.GLFW_KEY_1 && keyCode < GLFW.GLFW_KEY_1 + choices.size()) {
            choose(keyCode - GLFW.GLFW_KEY_1);
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return choices.isEmpty() || !canChoose;
    }

    @Override
    public void close() {
        if (choices.isEmpty() && canChoose && !answered) {
            answered = true;
            ClientPlayNetworking.send(new ChoicePayload(offset - 1));
        }
        super.close();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        // no blur: keep the world visible behind the dialogue
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        int x = boxX(), y = boxY(), w = boxW(), h = boxH();
        ctx.fill(x, y, x + w, y + h, 0xD0101014);
        int border = 0xFF000000 | color;
        ctx.fill(x, y, x + w, y + 1, border);
        ctx.fill(x, y + h - 1, x + w, y + h, border);
        ctx.fill(x, y, x + 1, y + h, border);
        ctx.fill(x + w - 1, y, x + w, y + h, border);

        // portrait: the face (and hat layer) of the character's skin
        int ps = 64, px = x + 12, py = y + (h - ps) / 2;
        ctx.fill(px - 2, py - 2, px + ps + 2, py + ps + 2, border);
        ctx.drawTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, skin, px, py, 8.0F, 8.0F, ps, ps, 8, 8, 64, 64);
        ctx.drawTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, skin, px, py, 40.0F, 8.0F, ps, ps, 8, 8, 64, 64);

        // name tag
        ctx.fill(x + 8, y - 14, x + 16 + this.textRenderer.getWidth(name), y, 0xD0101014);
        ctx.drawTextWithShadow(this.textRenderer, Text.literal(name), x + 12, y - 11, 0xFF000000 | color);

        // typed text
        String full = lines.get(line);
        String part = full.substring(0, Math.min(full.length(), (int) shown));
        int tx = px + ps + 14, ty = y + 12, tw = x + w - tx - 12;
        List<OrderedText> wrapped = this.textRenderer.wrapLines(StringVisitable.plain(part), tw);
        for (int i = 0; i < wrapped.size() && i < 6; i++) ctx.drawTextWithShadow(this.textRenderer, wrapped.get(i), tx, ty + i * 11, 0xFFFFFFFF);

        String hint;
        if (!atEnd()) hint = "Click / Space  (" + (line + 1) + "/" + lines.size() + ")";
        else if (choices.isEmpty()) hint = "Click / Space to continue";
        else hint = canChoose ? "Choose (1-" + choices.size() + ")" : "Waiting for the protagonist to choose...";
        ctx.drawTextWithShadow(this.textRenderer, Text.literal(hint), x + w - 8 - this.textRenderer.getWidth(hint), y + h - 12, 0xFF9A9AA0);

        super.render(ctx, mouseX, mouseY, delta);
    }
}
