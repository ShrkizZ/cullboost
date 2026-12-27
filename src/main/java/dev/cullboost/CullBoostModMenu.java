package dev.cullboost;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

/** Optional entrypoint: this class is loaded only when Mod Menu is installed. */
public final class CullBoostModMenu implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return CullBoostConfigScreen::new;
    }
}
