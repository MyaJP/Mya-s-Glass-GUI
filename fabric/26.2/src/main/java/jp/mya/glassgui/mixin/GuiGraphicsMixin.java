package jp.mya.glassgui.mixin;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import jp.mya.glassgui.GlassClient;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 本家のスプライト描画と、大きなテクスチャ描画をガラス風に置き換える */
@Mixin(GuiGraphicsExtractor.class)
public abstract class GuiGraphicsMixin {
    @Inject(method = "blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V", at = @At("HEAD"), cancellable = true)
    private void glass_gui$sprite(RenderPipeline pipeline, Identifier sprite, int x, int y, int w, int h, CallbackInfo ci) {
        if (GlassClient.sprite((GuiGraphicsExtractor) (Object) this, sprite, x, y, w, h, 0)) {
            ci.cancel();
        }
    }

    @Inject(method = "blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIII)V", at = @At("HEAD"), cancellable = true)
    private void glass_gui$spriteColored(RenderPipeline pipeline, Identifier sprite, int x, int y, int w, int h, int color, CallbackInfo ci) {
        if (GlassClient.sprite((GuiGraphicsExtractor) (Object) this, sprite, x, y, w, h, 0)) {
            ci.cancel();
        }
    }

    @Inject(method = "blit(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIII)V", at = @At("HEAD"), cancellable = true)
    private void glass_gui$texture10(RenderPipeline pipeline, Identifier texture, int x, int y, float u, float v,
                                     int w, int h, int texW, int texH, CallbackInfo ci) {
        if (GlassClient.texture((GuiGraphicsExtractor) (Object) this, texture, u == 0.0F, w, h)) {
            ci.cancel();
        }
    }

    @Inject(method = "blit(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIIIII)V", at = @At("HEAD"), cancellable = true)
    private void glass_gui$texture12(RenderPipeline pipeline, Identifier texture, int x, int y, float u, float v,
                                     int w, int h, int regionW, int regionH, int texW, int texH, CallbackInfo ci) {
        if (GlassClient.texture((GuiGraphicsExtractor) (Object) this, texture, u == 0.0F, w, h)) {
            ci.cancel();
        }
    }
}
