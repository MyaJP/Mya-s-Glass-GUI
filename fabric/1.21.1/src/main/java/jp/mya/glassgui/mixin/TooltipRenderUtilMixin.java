package jp.mya.glassgui.mixin;

import jp.mya.glassgui.GlassClient;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.TooltipRenderUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 1.21.1 のツールチップの背景をガラス風にする */
@Mixin(TooltipRenderUtil.class)
public abstract class TooltipRenderUtilMixin {
    @Inject(method = "renderTooltipBackground(Lnet/minecraft/client/gui/GuiGraphics;IIIII)V", at = @At("HEAD"), cancellable = true)
    private static void glass_gui$tooltip(GuiGraphics g, int x, int y, int w, int h, int z, CallbackInfo ci) {
        GlassClient.tooltip(g, x, y, w, h, z);
        ci.cancel();
    }
}
