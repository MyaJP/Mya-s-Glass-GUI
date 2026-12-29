package jp.mya.glassgui.mixin.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import jp.mya.glassgui.client.api.ReGlassApi;
import jp.mya.glassgui.client.api.ReGlassConfig;
import jp.mya.glassgui.client.api.WidgetStyle;

@Mixin(RecipeBookComponent.class)
public abstract class RecipeBookComponentMixin {
    @Shadow public abstract boolean isVisible();
    @Shadow private int getXOrigin() {
        throw new AssertionError();
    }
    @Shadow private int getYOrigin() {
        throw new AssertionError();
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void mya_glass_gui$renderRecipeBookGlass(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        ReGlassConfig cfg = ReGlassConfig.INSTANCE;
        if (!cfg.features.enableRedesign || !cfg.features.containers || !this.isVisible()) {
            return;
        }

        int x = this.getXOrigin();
        int y = this.getYOrigin();
        ReGlassApi.create(context)
                .dimensions(x, y, 147, 166)
                .cornerRadius(10)
                .style(mya_glass_gui$recipeBookStyle().layer(1))
                .screenSpace()
                .render();
    }

    @Unique
    private WidgetStyle mya_glass_gui$recipeBookStyle() {
        return WidgetStyle.create()
                .tint(0x000000, 0.18f);
    }
}

