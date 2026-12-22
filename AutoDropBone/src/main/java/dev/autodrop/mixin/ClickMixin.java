package dev.autodrop.mixin;

import dev.autodrop.Bot;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MultiPlayerGameMode.class)
public class ClickMixin {
    @Inject(method = "handleInventoryMouseClick", at = @At("HEAD"))
    private void autodrop$record(int containerId, int slot, int button, ClickType type, Player player, CallbackInfo ci) {
        Bot.record(containerId, slot, button, type, player);
    }
}
