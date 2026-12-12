package dev.thenu.mbp;

import com.mojang.blaze3d.platform.InputConstants;
import dev.thenu.mbp.client.gui.screen.PickWheelScreen;
import dev.thenu.mbp.config.ModConfigManager;
import dev.thenu.mbp.command.GradientCommands;
import dev.thenu.mbp.core.picker.HumanPicker;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.KeyMapping;

public class MultiBlockPickerClient implements ClientModInitializer {

    public static KeyMapping MODIFIER_KEY;

    @Override
    public void onInitializeClient() {
        KeyMapping.Category CATEGORY = KeyMapping.Category.register(Constants.id("mod_keybing_title"));

        MODIFIER_KEY = new KeyMapping(
                "key.mbp.palette_modifier_key",
                InputConstants.Type.KEYBOARD,
                InputConstants.KEY_LALT,
                CATEGORY);
        KeyMappingHelper.registerKeyMapping(MODIFIER_KEY);

        GradientCommands.register();
        ClientTickEvents.START_CLIENT_TICK.register(client -> {
            var cfg = ModConfigManager.CONFIG;
            if (!cfg.enableMod || !cfg.isModifierPressed()) return;
            if (client.gui.screen() != null) return;

            while (client.options.keyPickItem.consumeClick()) {
                PickWheelScreen.tryOpen(cfg);
            }
        });
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            HumanPicker.clearCache();
            HumanPicker.warmUp();
        });
    }
}
