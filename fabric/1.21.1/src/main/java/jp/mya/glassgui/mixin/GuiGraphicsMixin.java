package jp.mya.glassgui.mixin;

import jp.mya.glassgui.GlassClient;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 本家のスプライト描画と、大きなテクスチャ描画をガラス風に置き換える */
@Mixin(GuiGraphics.class)
public abstract class GuiGraphicsMixin {
    @Inject(method = "blitSprite(Lnet/minecraft/resources/ResourceLocation;IIII)V", at = @At("HEAD"), cancellable = true)
    private void glass_gui$sprite5(ResourceLocation sprite, int x, int y, int w, int h, CallbackInfo ci) {
        if (GlassClient.sprite((GuiGraphics) (Object) this, sprite, x, y, w, h, 0)) {
            ci.cancel();
        }
    }

    @Inject(method = "blitSprite(Lnet/minecraft/resources/ResourceLocation;IIIII)V", at = @At("HEAD"), cancellable = true)
    private void glass_gui$sprite6(ResourceLocation sprite, int x, int y, int z, int w, int h, CallbackInfo ci) {
        if (GlassClient.sprite((GuiGraphics) (Object) this, sprite, x, y, w, h, z)) {
            ci.cancel();
        }
    }

    @Inject(method = "innerBlit(Lnet/minecraft/resources/ResourceLocation;IIIIIFFFF)V", at = @At("HEAD"), cancellable = true)
    private void glass_gui$texture(ResourceLocation texture, int x1, int x2, int y1, int y2, int z,
                                   float minU, float maxU, float minV, float maxV, CallbackInfo ci) {
        if (GlassClient.texture((GuiGraphics) (Object) this, texture, minU == 0.0F, x2 - x1, y2 - y1)) {
            ci.cancel();
        }
    }
}
