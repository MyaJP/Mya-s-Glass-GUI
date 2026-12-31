package jp.mya.glassgui.mixin.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import jp.mya.glassgui.client.LiquidGlassUniforms;
import jp.mya.glassgui.client.api.ReGlassConfig;

@Mixin(Screen.class)
public class ScreenMixin {

    @Inject(
            method = "extractBlurredBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void mya_glass_gui$skipDuplicateBlur(GuiGraphicsExtractor context, CallbackInfo ci) {
        if (LiquidGlassUniforms.get().screenWantsBlur()) {
            ci.cancel();
        }
    }


    @Inject(
            method = "extractTransparentBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void mya_glass_gui$onRenderDarkening(GuiGraphicsExtractor context, CallbackInfo ci) {
        if (ReGlassConfig.INSTANCE.features.enableRedesign && ReGlassConfig.INSTANCE.features.cancelScreenDarkening) {
            ci.cancel();
        }
    }

    // Glass plates go into the background stratum, ahead of the background sprites (arrows, avatar, map), so those stay crisp.
    @Inject(method = "extractBackground", at = @At("HEAD"), require = 0)
    private void mya_glass_gui$platesFirst(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        // The HUD queued its glass without pinning the pass; pin it here, after the whole HUD, so the HUD sits behind the menu.
        if (LiquidGlassUniforms.get().hudDeferred) {
            LiquidGlassUniforms.get().tryApplyBlur(context);
            var pending = LiquidGlassUniforms.get().pendingHudItems;
            if (pending != null) {
                LiquidGlassUniforms.get().pendingHudItems = null;
                pending.accept(context);
            }
        }
        if ((Object) this instanceof jp.mya.glassgui.client.ContainerPlates plates) {
            plates.mya_glass_gui$drawPlates(context);
            jp.mya.glassgui.client.PlateFrame.drawn = true;
        }
    }
}
