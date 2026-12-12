package dev.thenu.mbp;

import com.mojang.blaze3d.platform.InputConstants;
import dev.thenu.compat.clothconfig.ClothConfigScreen;
import dev.thenu.mbp.client.gui.screen.PickWheelScreen;
import dev.thenu.mbp.config.ModConfig;
import dev.thenu.mbp.config.ModConfigManager;
import dev.thenu.mbp.command.GradientCommands;
import dev.thenu.mbp.core.picker.HumanPicker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = "mbp", dist = Dist.CLIENT)
public class MultiBlockPickerClient {

    public MultiBlockPickerClient(IEventBus modBus, ModContainer container) {
        modBus.addListener(this::onClientSetup);
        modBus.addListener(this::onRegisterKeyMappings);

        container.registerExtensionPoint(
                IConfigScreenFactory.class,
                (modContainer, parentScreen) -> ClothConfigScreen.create(parentScreen)
        );

        NeoForge.EVENT_BUS.addListener(this::onClientTickPre);
        NeoForge.EVENT_BUS.addListener(this::onPlayerLoggingIn);
        NeoForge.EVENT_BUS.addListener(GradientCommands::onRegisterClientCommands);
    }

    private void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(ModConfigManager::loadConfig);
    }

    public static final KeyMapping.Category CATEGORY =
            new KeyMapping.Category(Constants.id("mod_keybing_title"));

    public static KeyMapping MODIFIER_KEY;

    private void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.registerCategory(CATEGORY);

        MODIFIER_KEY = new KeyMapping(
                "key.mbp.palette_modifier_key",
                InputConstants.Type.KEYBOARD,
                InputConstants.KEY_LALT,
                CATEGORY
        );
        event.register(MODIFIER_KEY);
    }

    private void onClientTickPre(ClientTickEvent.Pre event) {
        Minecraft client = Minecraft.getInstance();
        ModConfig cfg = ModConfigManager.CONFIG;
        if (!cfg.enableMod || !cfg.isModifierPressed()) {
            return;
        }
        if (client.gui.screen() != null) {
            return;
        }

        while (client.options.keyPickItem.consumeClick()) {
            PickWheelScreen.tryOpen(cfg);
        }
    }

    private void onPlayerLoggingIn(ClientPlayerNetworkEvent.LoggingIn event) {
        HumanPicker.clearCache();
        HumanPicker.warmUp();
    }
}
