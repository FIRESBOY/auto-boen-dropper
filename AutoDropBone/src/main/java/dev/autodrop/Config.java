package dev.autodrop;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class Config {
    public static class Step {
        public String title, item, name;
        public int slot, button;
        public String type = "PICKUP";
    }

    public static class Profile {
        public String name, address, command = "shop", target = "minecraft:bone";
        public int buysPerCycle = 9;
        public List<Step> steps = new ArrayList<>();
        Profile() {}
        Profile(String name, String address) { this.name = name; this.address = address; }
    }

    public static class Data {
        public List<Profile> profiles = new ArrayList<>();
        public int selected = 0;
        public int clickDelay = 150, buyDelay = 100, dropDelay = 50, cycleWait = 1500, jitter = 0, perTick = 4;
        public int timeLimitMin = 30;
        public int uiSize = 70;
        public boolean autoDetect = true, hud = true, sounds = true, stopOnDamage = true;
    }

    public static Data data = new Data();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("autodrop.json"); }

    public static void load() {
        try {
            if (Files.exists(file())) data = GSON.fromJson(Files.readString(file()), Data.class);
        } catch (Exception e) {
            System.err.println("[AutoDrop Bone] config unreadable, using defaults: " + e);
            try { Files.copy(file(), file().resolveSibling("autodrop.broken.json")); } catch (Exception ignored) {}
            data = new Data();
        }
        if (data == null) data = new Data();
        if (data.profiles.isEmpty()) {
            data.profiles.add(new Profile("BananaSMP", "banana"));
            data.profiles.add(new Profile("BlockFun", "blockfun"));
        }
        data.selected = Math.max(0, Math.min(data.selected, data.profiles.size() - 1));
    }

    public static void save() {
        try { Files.writeString(file(), GSON.toJson(data)); }
        catch (Exception e) { System.err.println("[AutoDrop Bone] save failed: " + e); }
    }

    public static Profile current() { return data.profiles.get(data.selected); }
}
