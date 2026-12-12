package dev.thenu.mbp.mixin;

import dev.thenu.mbp.client.gui.screen.PickWheelScreen;
import dev.thenu.mbp.config.ModConfig;
import dev.thenu.mbp.config.ModConfigManager;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {

    @Inject(method = "pickBlockOrEntity", at = @At("HEAD"), cancellable = true)
    private void blockwheel$openWheel(CallbackInfo ci) {
        ModConfig config = ModConfigManager.CONFIG;
        if (PickWheelScreen.tryOpen(config)) {
            ci.cancel();
        }
    }
}
