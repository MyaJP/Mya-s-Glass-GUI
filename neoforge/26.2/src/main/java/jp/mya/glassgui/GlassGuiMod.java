package jp.mya.glassgui;

import jp.mya.glassgui.client.ReGlassClient;
import jp.mya.glassgui.client.screen.config.ReGlassConfigScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/** NeoForge entry point (client only). Rendering code is derived from ReGlass (MIT). */
@Mod(value = GlassGuiMod.MOD_ID, dist = Dist.CLIENT)
public final class GlassGuiMod {
    public static final String MOD_ID = "mya_glass_gui";

    public GlassGuiMod(ModContainer container) {
        new ReGlassClient().onInitializeClient();
        container.registerExtensionPoint(IConfigScreenFactory.class,
                (c, parent) -> new ReGlassConfigScreen(parent));
    }
}
