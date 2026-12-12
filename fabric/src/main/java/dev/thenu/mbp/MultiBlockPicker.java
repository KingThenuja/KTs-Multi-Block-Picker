package dev.thenu.mbp;

import dev.thenu.mbp.config.ModConfigManager;
import net.fabricmc.api.ModInitializer;

public class MultiBlockPicker implements ModInitializer {

    @Override
    public void onInitialize() {
        ModConfigManager.loadConfig();
    }
}
