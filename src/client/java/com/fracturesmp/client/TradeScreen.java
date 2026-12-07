package com.fracturesmp.client;

import com.fracturesmp.net.TradeBuyPayload;
import com.fracturesmp.net.TradePayload;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;

/** The cinematic trading screen: the trader on the left, your wallet under them, offers in tabs on the right. */
public class TradeScreen extends Screen {
    private static final Item[] CURRENCY = {Items.EMERALD, Items.IRON_INGOT, Items.GOLD_INGOT, Items.DIAMOND, Items.NETHERITE_INGOT};
    private static final String[] TAB_NAMES = {"BUY", "SELL", "EXCHANGE"};

    private final int entity, color;
    private final String name, role;
    private final Identifier skin;
    private final List<ItemStack> a, b, r;
    private final List<List<Integer>> tabs = new ArrayList<>();
    private int tab = 0, scroll = 0, age = 0, flashRow = -1, flashAge = 0;

    public TradeScreen(TradePayload p) {
        super(Text.literal("Trade"));
        JsonObject h = JsonParser.parseString(p.header()).getAsJsonObject();
        this.entity = h.get("entity").getAsInt();
        this.name = h.get("name").getAsString();
        this.role = h.has("role") ? h.get("role").getAsString() : "Merchant";
        this.skin = FighterRenderer.skinTexture(h.get("skin").getAsString());
        int c = h.get("color").getAsInt();
        int rr = (c >> 16) & 255, gg = (c >> 8) & 255, bb = c & 255;
        if (rr * 0.3 + gg * 0.59 + bb * 0.11 < 110) { rr += (255 - rr) / 2; gg += (255 - gg) / 2; bb += (255 - bb) / 2; }
        this.color = (rr << 16) | (gg << 8) | bb;
        this.a = p.costA();
        this.b = p.costB();
        this.r = p.result();
        for (int i = 0; i < 3; i++) tabs.add(new ArrayList<>());
        for (int i = 0; i < r.size(); i++) {
            boolean outCur = currency(r.get(i)), inCur = currency(a.get(i));
            tabs.get(outCur && inCur ? 2 : outCur ? 1 : 0).add(i);
        }
        for (int i = 0; i < 3; i++) if (!tabs.get(i).isEmpty()) { tab = i; break; }
    }

    private static boolean shift() {
        long h = MinecraftClient.getInstance().getWindow().getHandle();
        return org.lwjgl.glfw.GLFW.glfwGetKey(h, org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_SHIFT) == org.lwjgl.glfw.GLFW.GLFW_PRESS
                || org.lwjgl.glfw.GLFW.glfwGetKey(h, org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_SHIFT) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
    }

    private static boolean currency(ItemStack st) {
        for (Item it : CURRENCY) if (st.isOf(it)) return true;
        return false;
    }

    private static int have(Item item) {
        var p = MinecraftClient.getInstance().player;
        if (p == null) return 0;
        int n = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack st = p.getInventory().getStack(i);
            if (st.isOf(item)) n += st.getCount();
        }
        return n;
    }

    private boolean affordable(int i) {
        ItemStack x = a.get(i), y = b.get(i);
        if (!y.isEmpty() && y.isOf(x.getItem())) return have(x.getItem()) >= x.getCount() + y.getCount();
        return have(x.getItem()) >= x.getCount() && (y.isEmpty() || have(y.getItem()) >= y.getCount());
    }

    // ------------------------------------------------------------------ layout

    private int leftW() { return Math.min(170, this.width / 3); }
    private int listX() { return leftW() + 36; }
    private int listW() { return Math.min(360, this.width - listX() - 24); }
    private int listY() { return 54; }
    private int rowH() { return 26; }
    private int visibleRows() { return Math.max(1, (this.height - listY() - 40) / rowH()); }
    private List<Integer> rows() { return tabs.get(tab); }

    @Override
    public void tick() {
        age++;
        if (flashAge > 0) flashAge--;
        var p = MinecraftClient.getInstance().player;
        if (p == null) return; // (only in the CI preview)
        if (p.getEntityWorld().getEntityById(entity) == null || p.getEntityWorld().getEntityById(entity).squaredDistanceTo(p) > 100) close();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
    }

    private int rowAt(double mx, double my) {
        int x = listX(), y = listY();
        if (mx < x || mx >= x + listW() || my < y) return -1;
        int k = (int) ((my - y) / rowH()) + scroll;
        return k >= 0 && k < rows().size() && k - scroll < visibleRows() ? k : -1;
    }

    private int tabAt(double mx, double my) {
        int x = listX();
        if (my < listY() - 22 || my > listY() - 6) return -1;
        for (int i = 0; i < 3; i++) {
            if (tabs.get(i).isEmpty()) continue;
            int w = this.textRenderer.getWidth(TAB_NAMES[i]) + 16;
            if (mx >= x && mx < x + w) return i;
            x += w + 6;
        }
        return -1;
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubled) {
        double mouseX = click.x(), mouseY = click.y();
        int t = tabAt(mouseX, mouseY);
        if (t >= 0) {
            tab = t;
            scroll = 0;
            UiKit.playClick(1.2f);
            return true;
        }
        int k = rowAt(mouseX, mouseY);
        if (k >= 0) {
            int idx = rows().get(k);
            if (affordable(idx)) {
                ClientPlayNetworking.send(new TradeBuyPayload(entity, idx, shift() ? 1 : 0));
                flashRow = k;
                flashAge = 10;
                UiKit.playClick(1.6f);
            } else UiKit.playClick(0.5f);
            return true;
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        int max = Math.max(0, rows().size() - visibleRows());
        scroll = Math.max(0, Math.min(max, scroll - (int) Math.signum(verticalAmount)));
        return true;
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        float in = UiKit.ease((age + delta) / 8f);
        int W = this.width, H = this.height;
        ctx.fillGradient(0, 0, W, H, UiKit.alpha(0xB0000000, in), UiKit.alpha(0xE0000000, in));
        ctx.fill(0, 0, W, 16, 0xFF000000);
        ctx.fill(0, H - 16, W, H, 0xFF000000);

        // the trader
        int lw = leftW(), ps = Math.min(96, lw - 40), px = 24 + (lw - ps) / 2, py = 40 + Math.round((1 - in) * 10);
        UiKit.portrait(ctx, skin, px, py, ps, color, in);
        int ny = py + ps + 12;
        String nm = name.toUpperCase();
        float sc = Math.min(1.6f, (lw - 8) / (float) Math.max(1, this.textRenderer.getWidth(nm)));
        UiKit.big(ctx, this.textRenderer, nm, 24 + (lw - Math.round(this.textRenderer.getWidth(nm) * sc)) / 2, ny, sc, UiKit.alpha(0xFF000000 | color, in));
        UiKit.rule(ctx, 24, 24 + lw, ny + 16, color, in);
        String rl = role.toUpperCase();
        UiKit.text(ctx, this.textRenderer, rl, 24 + (lw - this.textRenderer.getWidth(rl)) / 2, ny + 22, UiKit.alpha(UiKit.MUTED, in));

        // wallet
        int wy = ny + 44;
        UiKit.text(ctx, this.textRenderer, "YOUR WALLET", 24, wy, UiKit.alpha(UiKit.GOLD, in));
        int wx = 24;
        wy += 12;
        for (Item it : CURRENCY) {
            int n = have(it);
            if (n == 0 && it != Items.EMERALD && it != Items.IRON_INGOT && it != Items.DIAMOND) continue;
            ctx.drawItem(new ItemStack(it), wx, wy);
            UiKit.text(ctx, this.textRenderer, String.valueOf(n), wx + 18, wy + 5, UiKit.alpha(n > 0 ? 0xFFFFFFFF : 0xFF6E6A75, in));
            wx += 24 + this.textRenderer.getWidth(String.valueOf(n));
            if (wx > lw) {
                wx = 24;
                wy += 18;
            }
        }

        // tabs
        int tx = listX();
        int hoverTab = tabAt(mouseX, mouseY);
        for (int i = 0; i < 3; i++) {
            if (tabs.get(i).isEmpty()) continue;
            int w = this.textRenderer.getWidth(TAB_NAMES[i]) + 16;
            boolean on = i == tab;
            ctx.fill(tx, listY() - 22, tx + w, listY() - 6, UiKit.alpha(on ? 0xEE1E1A26 : hoverTab == i ? 0xAA16131C : 0x880C0A10, in));
            if (on) ctx.fill(tx, listY() - 7, tx + w, listY() - 6, UiKit.alpha(0xFF000000 | color, in));
            UiKit.text(ctx, this.textRenderer, TAB_NAMES[i], tx + 8, listY() - 18, UiKit.alpha(on ? 0xFFFFFFFF : UiKit.MUTED, in));
            tx += w + 6;
        }

        // offers
        int x = listX(), w = listW();
        int hot = rowAt(mouseX, mouseY);
        ItemStack tip = ItemStack.EMPTY;
        List<Integer> list = rows();
        for (int k = scroll; k < list.size() && k - scroll < visibleRows(); k++) {
            int i = list.get(k);
            float ra = UiKit.ease((age + delta - (k - scroll) * 1.5f) / 8f);
            int y = listY() + (k - scroll) * rowH();
            boolean can = affordable(i), over = k == hot;
            int rx = x + Math.round((1 - ra) * 24);
            int bg = flashRow == k && flashAge > 0 ? 0xEE2A2414 : over ? 0xEE1E1A26 : 0xCC0E0C12;
            ctx.fillGradient(rx, y + 1, rx + w, y + rowH() - 1, UiKit.alpha(bg, ra), UiKit.alpha(0xCC07060A, ra));
            ctx.fill(rx, y + 1, rx + 2, y + rowH() - 1, UiKit.alpha(can ? (over ? 0xFF000000 | color : 0x66FFFFFF) : 0x88B3261E, ra));
            int cx = rx + 8, cy = y + 5;
            UiKit.item(ctx, this.textRenderer, a.get(i), cx, cy);
            if (over && mouseX >= cx && mouseX < cx + 16) tip = a.get(i);
            if (!b.get(i).isEmpty()) {
                UiKit.text(ctx, this.textRenderer, "+", cx + 19, cy + 4, UiKit.alpha(UiKit.MUTED, ra));
                UiKit.item(ctx, this.textRenderer, b.get(i), cx + 26, cy);
                if (over && mouseX >= cx + 26 && mouseX < cx + 42) tip = b.get(i);
            }
            int ox = cx + 50;
            UiKit.text(ctx, this.textRenderer, "→", ox, cy + 4, UiKit.alpha(UiKit.GOLD, ra));
            UiKit.item(ctx, this.textRenderer, r.get(i), ox + 12, cy);
            if (over && mouseX >= ox + 12 && mouseX < ox + 28) tip = r.get(i);
            String label = r.get(i).getName().getString();
            int right = can ? 0 : this.textRenderer.getWidth("CAN'T AFFORD") + 12;
            label = this.textRenderer.trimToWidth(label, w - (ox + 34 - rx) - right - 8);
            UiKit.text(ctx, this.textRenderer, label, ox + 34, cy + 4, UiKit.alpha(can ? 0xFFEDEAF2 : 0xFF8A8590, ra));
            if (!can) UiKit.text(ctx, this.textRenderer, "CAN'T AFFORD", rx + w - right, cy + 4, UiKit.alpha(0xFFD0433A, ra));
            else if (over) UiKit.text(ctx, this.textRenderer, "BUY", rx + w - 26, cy + 4, UiKit.alpha(UiKit.GOLD, ra));
        }
        if (list.size() > visibleRows()) {
            int trackH = visibleRows() * rowH();
            int thumb = Math.max(12, trackH * visibleRows() / list.size());
            int ty = listY() + (trackH - thumb) * scroll / Math.max(1, list.size() - visibleRows());
            ctx.fill(x + w + 4, listY(), x + w + 6, listY() + trackH, 0x33FFFFFF);
            ctx.fill(x + w + 4, ty, x + w + 6, ty + thumb, 0xFF000000 | color);
        }
        UiKit.text(ctx, this.textRenderer, "Click to buy  •  Shift-click to buy a stack  •  Esc to leave", listX(), H - 12, UiKit.alpha(UiKit.MUTED, in));
        super.render(ctx, mouseX, mouseY, delta);
        if (!tip.isEmpty()) UiKit.itemTooltip(ctx, this.textRenderer, tip, mouseX, mouseY);
    }
}
