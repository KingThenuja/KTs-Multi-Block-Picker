package dev.thenu.compat.modmenu;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import net.fabricmc.loader.api.FabricLoader;
import org.jspecify.annotations.Nullable;

public class ModMenuCompat implements ModMenuApi {
    @Override
    public @Nullable ConfigScreenFactory<?> getModConfigScreenFactory() {
        //Prevents crashes if you don't have Cloth Config
        if (!FabricLoader.getInstance().isModLoaded("cloth-config")) return null;


        return ClothConfigScreen::create;
    }
}
