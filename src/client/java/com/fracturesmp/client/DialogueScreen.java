package com.fracturesmp.client;

import com.fracturesmp.net.ChoicePayload;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.OrderedText;
import net.minecraft.text.StringVisitable;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/** Cinematic dialogue: letterbox, a glowing portrait, the speaker's name, typed-out lines and animated choice cards. */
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
    private boolean answered = false;
    private int age = 0, choiceAge = -1, hover = -1, lastTyped = 0;

    public DialogueScreen(String json) {
        super(Text.literal("Dialogue"));
        JsonObject o = JsonParser.parseString(json).getAsJsonObject();
        this.name = o.get("name").getAsString();
        this.skin = FighterRenderer.skinTexture(o.get("skin").getAsString());
        int nc = o.get("color").getAsInt();
        int r = (nc >> 16) & 255, g = (nc >> 8) & 255, b = nc & 255;
        if (r * 0.3 + g * 0.59 + b * 0.11 < 110) { // too dark to read: lift toward white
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

    // ------------------------------------------------------------------ layout

    private int bar() { return Math.max(18, this.height / 10); }
    private int portraitSize() { return Math.min(84, this.height / 4); }
    private int portraitX() { return 28; }
    private int portraitY() { return this.height - bar() - portraitSize() - 14; }
    private int textX() { return portraitX() + portraitSize() + 22; }
    private int textW() { return Math.min(440, this.width - textX() - 28); }
    private int nameY() { return portraitY() - 2; }
    /** Choice cards sit between the top bar and the speaker's name; with many choices they shrink, then split into two columns. */
    private int avail() { return nameY() - 8 - (bar() + 6); }
    private boolean compact() { return choices.size() * 25 > avail(); }
    private int rowH() { return compact() ? 16 : 20; }
    private int gap() { return compact() ? 3 : 5; }
    private int step() { return rowH() + gap(); }
    private int cols() { return choices.size() > 3 && choices.size() * step() > avail() ? 2 : 1; }
    private int perCol() { return (choices.size() + cols() - 1) / cols(); }
    private int rowW() { return cols() == 2 ? (this.width - 56 - 8) / 2 : Math.min(300, this.width - 60); }
    private int rowX(int i) { return cols() == 2 ? 28 + (i / perCol()) * (rowW() + 8) : this.width - rowW() - 28; }
    private int rowY(int i) {
        int top = Math.max(bar() + 6, nameY() - 8 - perCol() * step());
        return top + (i % perCol()) * step();
    }

    private boolean lineDone() { return shown >= lines.get(line).length(); }
    private boolean atEnd() { return line >= lines.size() - 1 && lineDone(); }
    private boolean choosing() { return atEnd() && !choices.isEmpty(); }

    @Override
    public void tick() {
        super.tick();
        age++;
        if (!lineDone()) {
            shown += 1.6F;
            if ((int) shown / 3 != lastTyped) {
                lastTyped = (int) shown / 3;
                UiKit.playTick();
            }
        }
        if (choosing() && choiceAge < 0) choiceAge = 0;
        if (choiceAge >= 0) choiceAge++;
    }

    private void choose(int idx) {
        if (answered || !canChoose) return;
        answered = true;
        UiKit.playClick(0.8f);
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
            UiKit.playClick(1.4f);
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

    private int rowAt(double mx, double my) {
        if (!choosing()) return -1;
        for (int i = 0; i < choices.size(); i++) {
            int x = rowX(i), y = rowY(i);
            if (mx >= x && mx < x + rowW() && my >= y && my < y + rowH()) return i;
        }
        return -1;
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubled) {
        int r = rowAt(click.x(), click.y());
        if (r >= 0) {
            choose(r);
            return true;
        }
        advance();
        return true;
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyInput input) {
        int keyCode = input.key();
        if (keyCode == GLFW.GLFW_KEY_SPACE || keyCode == GLFW.GLFW_KEY_ENTER) {
            if (choosing() && canChoose && hover >= 0) choose(hover);
            else advance();
            return true;
        }
        if (choosing() && canChoose && keyCode >= GLFW.GLFW_KEY_1 && keyCode < GLFW.GLFW_KEY_1 + choices.size()) {
            choose(keyCode - GLFW.GLFW_KEY_1);
            return true;
        }
        if (choosing() && (keyCode == GLFW.GLFW_KEY_UP || keyCode == GLFW.GLFW_KEY_W)) {
            hover = hover <= 0 ? choices.size() - 1 : hover - 1;
            return true;
        }
        if (choosing() && (keyCode == GLFW.GLFW_KEY_DOWN || keyCode == GLFW.GLFW_KEY_S)) {
            hover = (hover + 1) % choices.size();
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
        // the world stays visible: the screen draws its own vignette
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        float t = age + delta;
        float in = UiKit.ease(t / 10f);
        int W = this.width, H = this.height, bar = bar();

        // vignette rising from the bottom, and letterbox bars sliding in
        ctx.fillGradient(0, H / 3, W, H, 0x00000000, UiKit.alpha(0xEE000000, in));
        int barNow = Math.round(bar * in);
        ctx.fill(0, 0, W, barNow, 0xFF000000);
        ctx.fill(0, H - barNow, W, H, 0xFF000000);
        UiKit.rule(ctx, 0, W, H - barNow, color, in * 0.6f);

        // portrait
        int ps = portraitSize(), px = portraitX(), py = portraitY() + Math.round((1 - in) * 12);
        UiKit.portrait(ctx, skin, px, py, ps, color, in);

        // name + rule
        int tx = textX(), ny = nameY();
        UiKit.big(ctx, this.textRenderer, name.toUpperCase(), tx, ny, 1.6f, UiKit.alpha(0xFF000000 | color, in));
        UiKit.rule(ctx, tx - 6, tx + Math.max(160, Math.min(textW(), (int) (this.textRenderer.getWidth(name) * 1.6f) + 120)), ny + 17, color, in);

        // typed text (while hovering a choice that doesn't fit its card, its full wording shows here instead)
        String full = lines.get(line);
        boolean preview = false;
        if (choosing() && hover >= 0 && hover < choices.size() && this.textRenderer.getWidth(choices.get(hover)) > rowW() - 36) {
            full = "\u25B8 " + choices.get(hover);
            preview = true;
        }
        String part = preview ? full : full.substring(0, Math.min(full.length(), (int) shown));
        List<OrderedText> wrapped = this.textRenderer.wrapLines(StringVisitable.plain(part), textW());
        int ty = ny + 25;
        for (int i = 0; i < wrapped.size() && i < 6; i++)
            ctx.drawTextWithShadow(this.textRenderer, wrapped.get(i), tx, ty + i * 12, UiKit.alpha(preview ? UiKit.GOLD : 0xFFEDEAF2, in));
        if (lineDone() && !choosing() && (age / 8) % 2 == 0)
            UiKit.text(ctx, this.textRenderer, "▸", tx + 2 + (wrapped.isEmpty() ? 0 : this.textRenderer.getWidth(wrapped.get(wrapped.size() - 1))), ty + (Math.max(1, wrapped.size()) - 1) * 12, 0xFF000000 | color);

        // progress pips
        int pipY = H - bar + (bar - 4) / 2;
        for (int i = 0; i < lines.size(); i++) {
            int c = i < line ? 0x99FFFFFF : i == line ? 0xFF000000 | color : 0x33FFFFFF;
            ctx.fill(W - 28 - (lines.size() - i) * 10, pipY, W - 28 - (lines.size() - i) * 10 + 6, pipY + 4, UiKit.alpha(c, in));
        }
        String hint = choosing() ? (canChoose ? "1-" + choices.size() + "  or click" : "Waiting for the protagonist...") : "SPACE / CLICK";
        UiKit.text(ctx, this.textRenderer, hint, 28, pipY - 2, UiKit.alpha(UiKit.MUTED, in));

        // choice cards
        if (choosing()) {
            int mh = rowAt(mouseX, mouseY);
            if (mh >= 0) hover = mh;
            for (int i = 0; i < choices.size(); i++) {
                float ca = UiKit.ease((choiceAge + delta - i * 3) / 8f);
                if (ca <= 0) continue;
                boolean hot = i == hover && canChoose;
                int x = rowX(i) + Math.round((1 - ca) * 30) - (hot ? 6 : 0), y = rowY(i), w = rowW(), h = rowH();
                ctx.fillGradient(x, y, x + w, y + h, UiKit.alpha(hot ? 0xEE1E1A26 : 0xCC0E0C12, ca), UiKit.alpha(hot ? 0xEE141019 : 0xCC08070B, ca));
                ctx.fill(x, y, x + 2, y + h, UiKit.alpha(hot ? 0xFF000000 | color : 0x66FFFFFF, ca));
                if (hot) UiKit.rule(ctx, x, x + w, y + h - 1, color, ca);
                // number badge
                int ly = y + (h - 8) / 2;
                ctx.fill(x + 8, ly - 2, x + 20, ly + 9, UiKit.alpha(hot ? UiKit.GOLD : 0x55D9A441, ca));
                UiKit.text(ctx, this.textRenderer, String.valueOf(i + 1), x + 11, ly, UiKit.alpha(UiKit.INK, ca));
                String label = this.textRenderer.trimToWidth(choices.get(i), w - 36);
                UiKit.text(ctx, this.textRenderer, label, x + 28, ly, UiKit.alpha(canChoose ? (hot ? 0xFFFFFFFF : 0xFFCFCBD6) : 0xFF6E6A75, ca));
            }
        }
        super.render(ctx, mouseX, mouseY, delta);
    }
}
