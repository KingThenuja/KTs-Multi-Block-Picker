package dev.thenu.mbp;

import dev.thenu.mbp.config.ModConfigManager;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

@Mod(Constants.MOD_ID)
public class MultiBlockPicker {

    public MultiBlockPicker(IEventBus eventBus) {
        ModConfigManager.loadConfig();

    }
}