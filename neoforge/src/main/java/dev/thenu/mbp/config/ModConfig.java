package dev.thenu.mbp.config;

import com.mojang.blaze3d.platform.InputConstants;
import dev.thenu.mbp.MultiBlockPickerClient;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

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

    public boolean isModifierPressed() {
        KeyMapping km = MultiBlockPickerClient.MODIFIER_KEY;
        if (km == null || km.isUnbound()) {
            return false;
        }

        InputConstants.Key key = km.getKey();
        if (key.getType() == InputConstants.Type.KEYBOARD) {
            return InputConstants.isKeyDown(key.getValue());
        }
        return km.isDown();
    }

}