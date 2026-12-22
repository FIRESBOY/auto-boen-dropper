package dev.autodrop;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Random;

public class Bot {
    enum State { IDLE, OPEN, CLICK, BUY, DROP, WAIT }
    private static State state = State.IDLE;
    private static Config.Profile profile;
    private static int step, buys, droppedThisCycle;
    private static long nextAt, stateSince, startedAt, stoppedAt;
    private static float lastHealth;
    private static final Random RANDOM = new Random();

    public static int cycles, dropped;
    public static Config.Profile recording;
    private static Config.Profile scanTarget;
    public static final Deque<String> log = new ArrayDeque<>();

    public static boolean running() { return state != State.IDLE; }
    public static String runTime() {
        long s = startedAt == 0 ? 0 : ((running() ? System.currentTimeMillis() : stoppedAt) - startedAt) / 1000;
        return String.format("%02d:%02d", s / 60, s % 60);
    }
    public static void log(String m) {
        log.addLast(LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss")) + "  " + m);
        while (log.size() > 11) log.removeFirst();
    }
    private static void say(String m) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p != null) p.displayClientMessage(Component.literal("[AutoDrop Bone] " + m), false);
        log(m);
    }

    public static void detect() {
        var server = Minecraft.getInstance().getCurrentServer();
        if (!Config.data.autoDetect || server == null) return;
        String ip = server.ip.toLowerCase();
        for (int i = 0; i < Config.data.profiles.size(); i++) {
            String a = Config.data.profiles.get(i).address.toLowerCase();
            if (!a.isBlank() && ip.contains(a)) {
                Config.data.selected = i;
                log("server detected: " + Config.current().name);
                return;
            }
        }
    }

    public static void start() {
        Minecraft mc = Minecraft.getInstance();
        if (running() || mc.player == null) return;
        profile = Config.current();
        if (recording != null) { say("finish or cancel the recording first"); return; }
        if (profile.command.isBlank() || profile.steps.isEmpty()) { say(profile.name + " has no shop steps yet. Open U > Servers > Scan."); return; }
        cycles = 0; dropped = 0;
        startedAt = System.currentTimeMillis();
        lastHealth = mc.player.getHealth();
        go(State.OPEN, 0);
        say("started on " + profile.name);
    }

    public static void stop(String why) {
        if (!running()) return;
        state = State.IDLE;
        stoppedAt = System.currentTimeMillis();
        say("stopped: " + why);
        chime();
    }

    private static void chime() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p != null && Config.data.sounds) p.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.6f, 1f);
    }

    private static void go(State s, int delay) {
        state = s;
        stateSince = System.currentTimeMillis();
        wait(delay);
    }

    private static void wait(int delay) {
        int j = Config.data.jitter > 0 ? RANDOM.nextInt(Config.data.jitter + 1) : 0;
        nextAt = System.currentTimeMillis() + delay + j;
    }

    public static void tick(Minecraft mc) {
        if (!running()) return;
        if (mc.player == null || mc.gameMode == null) { stop("left the world"); return; }
        if (Config.data.stopOnDamage && mc.player.getHealth() < lastHealth) { stop("you took damage"); return; }
        lastHealth = mc.player.getHealth();
        if (Config.data.timeLimitMin > 0 && System.currentTimeMillis() - startedAt > Config.data.timeLimitMin * 60_000L) { stop("time limit reached"); return; }
        // several actions per tick are possible only when the delay is 0
        for (int i = 0; i < Math.max(1, Config.data.perTick) && running() && System.currentTimeMillis() >= nextAt; i++) {
            if (!act(mc)) break;
        }
    }

    /** Returns true if something happened, false if still waiting for the server. */
    private static boolean act(Minecraft mc) {
        LocalPlayer p = mc.player;
        long waited = System.currentTimeMillis() - stateSince;
        switch (state) {
            case OPEN -> {
                if (p.containerMenu != p.inventoryMenu) p.closeContainer();
                p.connection.sendCommand(profile.command);
                step = 0; buys = 0; droppedThisCycle = 0;
                go(State.CLICK, Config.data.clickDelay);
            }
            case CLICK, BUY -> {
                Config.Step s = profile.steps.get(state == State.BUY ? profile.steps.size() - 1 : step);
                if (state == State.BUY && (buys >= profile.buysPerCycle || p.getInventory().getFreeSlot() < 0)) {
                    p.closeContainer();
                    go(State.DROP, Config.data.dropDelay);
                    return true;
                }
                int slot = find(mc, s);
                if (slot < 0) {
                    // a confirm button can close or change the menu after one purchase
                    if (state == State.BUY && waited > 1500) {
                        p.closeContainer();
                        go(State.DROP, Config.data.dropDelay);
                        return true;
                    }
                    if (waited > 6000) stop("shop menu did not match, scan this server again");
                    return false;
                }
                mc.gameMode.handleInventoryMouseClick(p.containerMenu.containerId, slot, s.button, ClickType.valueOf(s.type), p);
                stateSince = System.currentTimeMillis();
                if (state == State.BUY || step == profile.steps.size() - 1) {
                    buys++;
                    state = State.BUY;
                    wait(Config.data.buyDelay);
                } else {
                    step++;
                    wait(Config.data.clickDelay);
                }
            }
            case DROP -> {
                // inventory menu slots 9-44 are the main inventory and hotbar
                for (int i = 9; i <= 44; i++) {
                    ItemStack stack = p.inventoryMenu.getSlot(i).getItem();
                    if (stack.isEmpty() || !id(stack).equals(profile.target)) continue;
                    int count = stack.getCount();
                    mc.gameMode.handleInventoryMouseClick(p.inventoryMenu.containerId, i, 1, ClickType.THROW, p);
                    dropped += count;
                    droppedThisCycle += count;
                    stateSince = System.currentTimeMillis();
                    wait(Config.data.dropDelay);
                    return true;
                }
                // give a slow server time to send the bought items
                if (waited < 1500) return false;
                if (droppedThisCycle == 0) { stop("no bones arrived, check your balance"); return false; }
                cycles++;
                log("cycle " + cycles + ": dropped " + droppedThisCycle);
                go(State.WAIT, Config.data.cycleWait);
            }
            case WAIT -> go(State.OPEN, 0);
            default -> { return false; }
        }
        return true;
    }

    private static String id(ItemStack s) { return BuiltInRegistries.ITEM.getKey(s.getItem()).toString(); }

    private static int find(Minecraft mc, Config.Step s) {
        if (!(mc.screen instanceof AbstractContainerScreen<?> screen) || !screen.getTitle().getString().equals(s.title)) return -1;
        AbstractContainerMenu menu = screen.getMenu();
        if (s.slot < menu.slots.size() && matches(menu.getSlot(s.slot).getItem(), s)) return s.slot;
        // the button may have moved, but never search your own inventory (the last 36 slots)
        for (int i = 0; i < menu.slots.size() - 36; i++) if (matches(menu.getSlot(i).getItem(), s)) return i;
        return -1;
    }

    private static boolean matches(ItemStack stack, Config.Step s) {
        return !stack.isEmpty() && id(stack).equals(s.item) && stack.getHoverName().getString().equals(s.name);
    }

    // ---- learning a new shop ----
    public static void scan(Config.Profile p) {
        stop("scanning a shop");
        scanTarget = p;
        recording = new Config.Profile();
        recording.command = "";
        say("type the shop command, click through to bone, buy it ONCE, then press U and Save");
    }

    public static void recordCommand(String command) {
        if (recording != null && !running()) {
            recording.command = command;
            recording.steps.clear();
            log("recorded /" + command);
        }
    }

    public static void record(int containerId, int slot, int button, ClickType type, Player player) {
        if (recording == null || running() || containerId == player.inventoryMenu.containerId) return;
        AbstractContainerMenu menu = player.containerMenu;
        var screen = Minecraft.getInstance().screen;
        if (screen == null || slot < 0 || slot >= menu.slots.size() - 36) return;
        ItemStack stack = menu.getSlot(slot).getItem();
        if (stack.isEmpty()) return;
        Config.Step s = new Config.Step();
        s.title = screen.getTitle().getString();
        s.item = id(stack);
        s.name = stack.getHoverName().getString();
        s.slot = slot;
        s.button = button;
        s.type = type.name();
        recording.steps.add(s);
        log("recorded click: " + s.name + " (slot " + slot + ")");
    }

    public static boolean saveRecording() {
        if (recording == null || recording.command.isBlank() || recording.steps.isEmpty()) {
            say("nothing to save: type the shop command and buy bone once");
            return false;
        }
        scanTarget.command = recording.command;
        scanTarget.steps = recording.steps;
        recording = null;
        Config.save();
        say("shop saved");
        return true;
    }
}
