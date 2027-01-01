package jp.mya.glassgui.mixin.client;

import jp.mya.glassgui.client.GuiPattern;
import jp.mya.glassgui.client.api.ReGlassConfig;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.recipebook.RecipeBookPage;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(RecipeBookPage.class)
public abstract class RecipeBookPageMixin {
    @Redirect(
            method = "extractRenderState",
            require = 0,
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V"
            )
    )
    private void mya_glass_gui$pageNumber(GuiGraphicsExtractor context, Font font, Component text, int x, int y, int color) {
        ReGlassConfig cfg = ReGlassConfig.INSTANCE;
        if (!cfg.features.enableRedesign || !cfg.features.containers || !GuiPattern.accent()) {
            context.text(font, text, x, y, color);
            return;
        }
        context.text(font, text, x, y, GuiPattern.INK_SECONDARY, false);
    }
}
