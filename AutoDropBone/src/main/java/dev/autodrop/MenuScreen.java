package dev.autodrop;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

public class MenuScreen extends Screen {
    private static final int W = 400, H = 246;
    private static final int LIME = 0xFFA3E635, BG = 0xFF17181C, CARD = 0xFF1E2025, BTN = 0xFF2A2E35, LINE = 0xFF30333A, TEXT = 0xFFE8EAEE, MUTED = 0xFF7D828C;
    private static final Style MONO = Style.EMPTY.withFont(new FontDescription.Resource(Identifier.fromNamespaceAndPath("autodrop", "mono")));

    private enum Page { START, CONTROL, SERVERS, SPEED, STATS, SETTINGS, SAFETY, ABOUT, EDITOR, ADD, LOG }
    private static Page page = Page.START;
    // 7x7 pixel icons for the sidebar
    private static final String[][] ICONS = {
        {"0100000","0110000","0111000","0111100","0111000","0110000","0100000"},
        {"1110111","1110111","1110111","0000000","1110111","1110111","1110111"},
        {"1111111","1000001","1111111","0000000","1111111","1000001","1111111"},
        {"0001100","0011000","0110000","1111110","0001100","0011000","0110000"},
        {"0000011","0000011","0011011","0011011","1111011","1111011","1111111"},
        {"0010100","0111110","1110111","0100010","1110111","0111110","0010100"},
        {"1111111","1111111","1111111","0111110","0111110","0011100","0001000"},
        {"0001000","0000000","0011000","0001000","0001000","0001000","0011100"}};

    private record Hit(int x, int y, int w, int h, IntConsumer click) {}
    private final List<Hit> hits = new ArrayList<>();
    private GuiGraphics g;
    private float scale = 1;
    private int left, top, mx, my;
    private String editing, buffer = "";
    private Consumer<String> commit;
    private IntConsumer dragging;

    public MenuScreen() { super(Component.literal("AutoDrop Bone")); }

    static Component mono(String s) { return Component.literal(s).withStyle(MONO); }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) { graphics.fill(0, 0, width, height, 0x88000000); }
    @Override public void removed() { finishEdit(); Config.save(); }

    private void box(int x, int y, int w, int h, int color) {
        g.fill(x + 2, y, x + w - 2, y + h, color);
        g.fill(x, y + 2, x + 2, y + h - 2, color);
        g.fill(x + w - 2, y + 2, x + w, y + h - 2, color);
        g.fill(x + 1, y + 1, x + 2, y + 2, color);
        g.fill(x + w - 2, y + 1, x + w - 1, y + 2, color);
        g.fill(x + 1, y + h - 2, x + 2, y + h - 1, color);
        g.fill(x + w - 2, y + h - 2, x + w - 1, y + h - 1, color);
    }
    private void text(String s, int x, int y, int color) { g.drawString(font, mono(s), x, y, color, false); }
    private int tw(String s) { return font.width(mono(s)); }
    private void click(int x, int y, int w, int h, Runnable r) { hits.add(new Hit(x, y, w, h, px -> r.run())); }

    private int button(String label, int right, int y, boolean lime, Runnable r) {
        int w = tw(label) + 14, x = right - w;
        boolean hover = mx >= x && mx < right && my >= y && my < y + 16;
        box(x, y, w, 16, lime ? (hover ? 0xFFB8F055 : LIME) : (hover ? 0xFF3A3F48 : BTN));
        text(label, x + 7, y + 4, lime ? 0xFF13200A : TEXT);
        click(x, y, w, 16, r);
        return x - 5;
    }

    private void row(int i, String name, String sub, boolean active) {
        int y = 46 + i * 30;
        box(48, y, 340, 27, CARD);
        if (active) g.fill(48, y + 2, 50, y + 25, LIME);
        text(name, 57, y + 4, TEXT);
        text(sub, 57, y + 15, MUTED);
    }

    private void toggle(int i, String name, String sub, boolean on, Runnable r) {
        row(i, name, sub, on);
        button(on ? "ON" : "OFF", 382, 51 + i * 30, on, r);
    }

    private void slider(int i, String name, int value, int min, int max, int inc, String unit, IntConsumer set) {
        int y = 46 + i * 30;
        box(48, y, 340, 27, CARD);
        String v = value + unit;
        text(name, 57, y + 5, TEXT);
        text(v, 379 - tw(v), y + 5, LIME);
        box(57, y + 18, 322, 4, BTN);
        g.fill(57, y + 18, 57 + Math.max(2, 322 * (value - min) / (max - min)), y + 22, LIME);
        hits.add(new Hit(57, y + 14, 323, 12, px -> {
            int raw = min + Math.round((max - min) * Math.max(0, Math.min(1, (px - 57) / 322f)));
            set.accept(Math.max(min, Math.min(max, Math.round(raw / (float) inc) * inc)));
        }));
    }

    private void stat(int x, int y, int w, String value, String label) {
        box(x, y, w, 34, CARD);
        text(value, x + 8, y + 7, LIME);
        text(label, x + 8, y + 21, MUTED);
    }

    private void field(int i, String label, String value, Consumer<String> set) {
        row(i, label, label.equals(editing) ? buffer + "_" : value, label.equals(editing));
        button(label.equals(editing) ? "OK" : "EDIT", 382, 51 + i * 30, false, () -> {
            if (label.equals(editing)) finishEdit();
            else { finishEdit(); editing = label; buffer = value; commit = set; }
        });
    }

    private void finishEdit() {
        if (editing != null) commit.accept(buffer.trim());
        editing = null;
    }

    private void startOrStop() {
        if (Bot.running()) Bot.stop("you pressed stop");
        else { Config.save(); onClose(); Bot.start(); }
    }

    private void addServer() {
        var server = minecraft.getCurrentServer();
        String ip = server == null ? "" : server.ip;
        var p = new Config.Profile(server == null ? "Singleplayer test" : ip, ip);
        Config.data.profiles.add(p);
        Config.data.selected = Config.data.profiles.size() - 1;
        Bot.scan(p);
        onClose();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        g = graphics;
        hits.clear();
        // keep the size still while a slider is dragged
        if (dragging == null) scale = Math.min(Config.data.uiSize / 100f, Math.min((width - 8f) / W, (height - 8f) / H));
        left = (int) ((width - W * scale) / 2);
        top = (int) ((height - H * scale) / 2);
        mx = (int) ((mouseX - left) / scale);
        my = (int) ((mouseY - top) / scale);
        g.pose().pushMatrix();
        g.pose().translate(left, top);
        g.pose().scale(scale, scale);

        box(-1, -1, W + 2, H + 2, LINE);
        box(0, 0, W, H, BG);
        g.fill(37, 0, 38, H, LINE);
        box(8, 8, 22, 22, LIME);
        text("AD", 19 - tw("AD") / 2, 15, 0xFF13200A);
        Page tab = page == Page.EDITOR || page == Page.ADD ? Page.SERVERS : page == Page.LOG ? Page.STATS : page;
        for (int i = 0; i < ICONS.length; i++) {
            Page target = Page.values()[i];
            int y = 38 + i * 26;
            if (tab == target) box(7, y, 24, 22, 0xFF24272D);
            for (int r = 0; r < 7; r++) for (int c = 0; c < 7; c++)
                if (ICONS[i][r].charAt(c) == '1') g.fill(12 + c * 2, y + 4 + r * 2, 14 + c * 2, y + 6 + r * 2, tab == target ? LIME : MUTED);
            click(7, y, 24, 22, () -> { finishEdit(); page = target; });
        }

        Config.Data d = Config.data;
        Config.Profile p = Config.current();
        if (page == Page.ADD && Bot.recording == null) page = Page.SERVERS;
        if (Bot.recording != null && page == Page.SERVERS) page = Page.ADD;
        text("autodrop bone", 48, 14, TEXT);
        text("/ " + page.name().toLowerCase(), 56 + tw("autodrop bone"), 14, LIME);
        g.fill(38, H - 20, W, H - 19, LINE);
        g.fill(48, H - 12, 52, H - 8, Bot.running() ? LIME : MUTED);
        text((Bot.running() ? "RUNNING" : "IDLE") + "   " + clip(p.name, 24) + "   U: MENU  J: STOP", 58, H - 14, MUTED);
        String go = Bot.running() ? "STOP BOT" : "START BOT";

        switch (page) {
            case START -> {
                button(go, 388, 9, true, this::startOrStop);
                box(48, 46, 340, 62, CARD);
                g.fill(48, 48, 50, 106, LIME);
                text(clip(p.name, 40), 62, 62, TEXT);
                text(p.steps.isEmpty() ? "needs a shop scan (Servers > Scan)" : "profile ready, /" + p.command, 62, 82, p.steps.isEmpty() ? 0xFFFFB347 : MUTED);
                stat(48, 116, 110, d.buyDelay + " ms", "buy delay");
                stat(163, 116, 110, d.cycleWait + " ms", "cycle wait");
                stat(278, 116, 110, Bot.running() ? "On" : "Off", "bot state");
            }
            case CONTROL -> {
                button(go, 388, 9, true, this::startOrStop);
                stat(48, 46, 110, "" + Bot.dropped, "bones dropped");
                stat(163, 46, 110, "" + Bot.cycles, "cycles");
                stat(278, 46, 110, Bot.runTime(), "run time");
                slider(2, "Buy delay", d.buyDelay, 0, 1000, 10, " ms", v -> d.buyDelay = v);
                slider(3, "Drop delay", d.dropDelay, 0, 1000, 10, " ms", v -> d.dropDelay = v);
                slider(4, "Cycle wait", d.cycleWait, 0, 10000, 100, " ms", v -> d.cycleWait = v);
            }
            case SERVERS -> {
                button("+ ADD SERVER", 388, 9, true, this::addServer);
                int first = Math.max(0, d.selected - 5);
                for (int i = first; i < Math.min(d.profiles.size(), first + 6); i++) {
                    Config.Profile s = d.profiles.get(i);
                    int index = i, y = 51 + (i - first) * 30;
                    row(i - first, clip(s.name, 24), s.steps.isEmpty() ? "scan needed" : s.steps.size() + " steps saved", i == d.selected);
                    int x = button("SCAN", 382, y, false, () -> { d.selected = index; Bot.scan(s); onClose(); });
                    x = button("EDIT", x, y, false, () -> { d.selected = index; page = Page.EDITOR; });
                    button(i == d.selected ? "ACTIVE" : "USE", x, y, i == d.selected, () -> { if (!Bot.running()) d.selected = index; });
                }
            }
            case ADD -> {
                Config.Profile r = Bot.recording;
                button("SAVE SERVER", 388, 9, true, () -> { if (Bot.saveRecording()) page = Page.SERVERS; });
                row(0, "1  Open shop", r.command.isBlank() ? "type the shop command in chat" : "/" + r.command, !r.command.isBlank());
                row(1, "2  Click to bone, buy once", r.steps.size() + " clicks recorded", !r.steps.isEmpty());
                row(2, "3  Last click", r.steps.isEmpty() ? "waiting" : clip(r.steps.get(r.steps.size() - 1).name, 40), !r.steps.isEmpty());
                row(3, "4  Check, then save", "the last click must be the buy button", false);
                button("CANCEL", 388, 176, false, () -> { Bot.recording = null; page = Page.SERVERS; });
            }
            case EDITOR -> {
                button("DONE", 388, 9, true, () -> { finishEdit(); Config.save(); page = Page.SERVERS; });
                field(0, "Name", p.name, v -> p.name = v);
                field(1, "Address contains (auto-detect)", p.address, v -> p.address = v);
                field(2, "Shop command", p.command, v -> p.command = v.replaceFirst("^/", ""));
                field(3, "Item to drop", p.target, v -> p.target = v);
                slider(4, "Buy clicks per cycle", p.buysPerCycle, 1, 36, 1, "", v -> p.buysPerCycle = v);
                if (d.profiles.size() > 1 && !Bot.running()) button("DELETE", 388, 198, false, () -> {
                    editing = null;
                    d.profiles.remove(d.selected);
                    d.selected = 0;
                    page = Page.SERVERS;
                });
            }
            case SPEED -> {
                int x = button("FAST", 388, 9, d.buyDelay == 0, () -> preset(50, 0, 0, 300, 9));
                x = button("NORMAL", x, 9, d.buyDelay == 100, () -> preset(150, 100, 50, 1500, 4));
                button("SAFE", x, 9, d.buyDelay == 300, () -> preset(350, 300, 150, 3000, 1));
                slider(0, "Menu click delay", d.clickDelay, 0, 2000, 10, " ms", v -> d.clickDelay = v);
                slider(1, "Buy delay", d.buyDelay, 0, 1000, 10, " ms", v -> d.buyDelay = v);
                slider(2, "Drop delay", d.dropDelay, 0, 1000, 10, " ms", v -> d.dropDelay = v);
                slider(3, "Cycle wait", d.cycleWait, 0, 10000, 100, " ms", v -> d.cycleWait = v);
                slider(4, "Random extra delay", d.jitter, 0, 500, 10, " ms", v -> d.jitter = v);
                slider(5, "Actions per tick (at 0 ms)", d.perTick, 1, 36, 1, "", v -> d.perTick = v);
            }
            case STATS -> {
                button("LOG", 388, 9, true, () -> page = Page.LOG);
                stat(48, 46, 168, "" + Bot.dropped, "bones dropped");
                stat(220, 46, 168, "" + Bot.cycles, "cycles");
                stat(48, 86, 168, Bot.runTime(), "run time");
                stat(220, 86, 168, Bot.cycles == 0 ? "0" : "" + Bot.dropped / Bot.cycles, "bones per cycle");
                button("RESET", 388, 130, false, () -> { if (!Bot.running()) { Bot.dropped = 0; Bot.cycles = 0; } });
            }
            case LOG -> {
                button("CLEAR", 388, 9, true, Bot.log::clear);
                box(48, 36, 340, 180, CARD);
                int y = 44;
                for (String line : Bot.log) { text(clip(line, 62), 56, y, TEXT); y += 15; }
            }
            case ABOUT -> {
                box(48, 46, 340, 76, CARD);
                g.fill(48, 48, 50, 120, LIME);
                text("AutoDrop Bone", 62, 58, TEXT);
                text("Version 1.0.0  for Fabric 1.21.11", 62, 76, MUTED);
                text("Made by iamsilentyt", 62, 98, LIME);
                row(3, "What it does", "buys bones from the shop and drops them", false);
                row(4, "Keys", "U opens the menu, J stops the bot", false);
            }
            case SETTINGS -> {
                toggle(0, "Auto-detect server", "picks the profile when you join", d.autoDetect, () -> d.autoDetect = !d.autoDetect);
                toggle(1, "HUD", "small status at the top right", d.hud, () -> d.hud = !d.hud);
                toggle(2, "Sounds", "plays when the bot stops", d.sounds, () -> d.sounds = !d.sounds);
                row(3, "Keys", "U opens this menu (change in Controls), J stops", false);
                slider(4, "Menu size", d.uiSize, 50, 100, 5, " %", v -> d.uiSize = v);
            }
            case SAFETY -> {
                toggle(0, "Stop on damage", "instant", d.stopOnDamage, () -> d.stopOnDamage = !d.stopOnDamage);
                slider(1, "Time limit (0 = none)", d.timeLimitMin, 0, 240, 5, " min", v -> d.timeLimitMin = v);
                row(2, "Shop changed", "always stops after 6 s on an unknown menu", true);
                row(3, "No bones arrived", "always stops, for example on low balance", true);
            }
        }
        g.pose().popMatrix();
    }

    private void preset(int click, int buy, int drop, int cycle, int perTick) {
        Config.Data d = Config.data;
        d.clickDelay = click; d.buyDelay = buy; d.dropDelay = drop; d.cycleWait = cycle; d.perTick = perTick;
    }

    private static String clip(String s, int n) { return s.length() > n ? s.substring(0, n - 1) + "~" : s; }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubled) {
        int x = (int) ((e.x() - left) / scale), y = (int) ((e.y() - top) / scale);
        for (Hit h : List.copyOf(hits)) {
            if (x >= h.x && x < h.x + h.w && y >= h.y && y < h.y + h.h) {
                if (h.h == 12) dragging = h.click;
                h.click.accept(x);
                return true;
            }
        }
        return super.mouseClicked(e, doubled);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (dragging == null) return false;
        dragging.accept((int) ((e.x() - left) / scale));
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        dragging = null;
        return super.mouseReleased(e);
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (editing != null) {
            if (e.key() == GLFW.GLFW_KEY_ENTER) finishEdit();
            else if (e.key() == GLFW.GLFW_KEY_ESCAPE) editing = null;
            else if (e.key() == GLFW.GLFW_KEY_BACKSPACE && !buffer.isEmpty()) buffer = buffer.substring(0, buffer.length() - 1);
            return true;
        }
        if (e.key() == GLFW.GLFW_KEY_U) { onClose(); return true; }
        return super.keyPressed(e);
    }

    @Override
    public boolean charTyped(CharacterEvent e) {
        if (editing == null || buffer.length() >= 60) return false;
        buffer += e.codepointAsString();
        return true;
    }
}
