package jp.mya.glassgui.mixin.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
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
        // Modal look: container GUIs keep the vanilla background blur behind the plate.
        if ((Object) this instanceof AbstractContainerScreen<?>) {
            return;
        }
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
        // Modal look: container GUIs keep the vanilla dimming (scrim) behind the plate.
        if ((Object) this instanceof AbstractContainerScreen<?>) {
            return;
        }
        if (ReGlassConfig.INSTANCE.features.enableRedesign && ReGlassConfig.INSTANCE.features.cancelScreenDarkening) {
            ci.cancel();
        }
    }
}
