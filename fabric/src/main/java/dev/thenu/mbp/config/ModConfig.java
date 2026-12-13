package dev.thenu.mbp.config;

import com.mojang.blaze3d.platform.InputConstants;
import dev.thenu.mbp.MultiBlockPickerClient;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;

public class ModConfig {

    public int modifierKey = InputConstants.KEY_LALT;
    public int numberOfSuggestions = 6;
    public double diversity = 0.35;
    public double maxDissimilarity = 0.45;
    public boolean preferFullCubes = true;
    public boolean useGradients = true;
    public boolean enableMod = true;
    public boolean creativeUsesAllBlocks = true;
    public int numberOfRings = 1;
    public boolean showLogs = false;

    public boolean isModifierPressed() {
        KeyMapping km = MultiBlockPickerClient.MODIFIER_KEY;
        if (km == null) return false;
        InputConstants.Key key = KeyMappingHelper.getBoundKeyOf(km);
        if (key.getType() == InputConstants.Type.KEYBOARD) {
            return InputConstants.isKeyDown(key.getValue());
        }
        return km.isDown();
    }
}