package dev.autodrop;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

public class AutoDrop implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        Config.load();
        KeyMapping.Category cat = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("autodrop", "main"));
        KeyMapping open = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.autodrop.open", GLFW.GLFW_KEY_U, cat));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (open.consumeClick()) if (mc.screen == null) mc.setScreen(new MenuScreen());
            // J is an emergency stop that also works while a shop menu is open
            if (Bot.running() && InputConstants.isKeyDown(mc.getWindow(), GLFW.GLFW_KEY_J)) Bot.stop("stopped with J");
            Bot.tick(mc);
        });
        ClientSendMessageEvents.COMMAND.register(Bot::recordCommand);
        ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> mc.execute(Bot::detect));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> mc.execute(() -> { Bot.stop("disconnected"); Bot.recording = null; }));
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("autodrop", "hud"), (g, delta) -> {
            Minecraft mc = Minecraft.getInstance();
            if (!Config.data.hud || mc.screen != null || (!Bot.running() && Bot.recording == null)) return;
            String text = Bot.recording != null ? "Recording shop: buy bone once, then press U" : "AutoDrop Bone: " + Bot.dropped + " bones, " + Bot.cycles + " cycles  [J stop]";
            var t = MenuScreen.mono(text);
            int w = mc.font.width(t) + 20, x = g.guiWidth() - w - 6;
            g.fill(x, 6, x + w, 24, 0xEE17181C);
            g.fill(x, 6, x + 3, 24, 0xFFA3E635);
            g.drawString(mc.font, t, x + 10, 11, 0xFFE8EAEE, false);
        });
    }
}
