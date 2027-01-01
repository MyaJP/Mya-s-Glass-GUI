package jp.mya.glassgui.mixin.client;

import jp.mya.glassgui.client.GuiPattern;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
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
        // Centred on the recipe content (x+73.5) and 4px clear of the container so the two black rims do not merge.
        // Same top and bottom as the container plate beside it.
        int top = y;
        int height = 166;
        int plateTop = jp.mya.glassgui.client.PlateFrame.top;
        int plateBottom = jp.mya.glassgui.client.PlateFrame.bottom;
        if (plateBottom > plateTop && Math.abs(plateTop - y) < 20 && Math.abs(plateBottom - (y + 166)) < 20) {
            top = plateTop;
            height = plateBottom - plateTop;
        }
        ReGlassApi.create(context)
                .dimensions(x + 3, top, 140, height)
                .cornerRadius(14)
                .style(WidgetStyle.create().layer(1))
                .screenSpace()
                .render();

        // The 5x4 recipe grid sits on one recessed plate (like the slot groups), not on separate glass cells.
        boolean plates = GuiPattern.plates();
        ReGlassApi.create(context)
                .dimensions(x + (plates ? 7 : 12), y + (plates ? 28 : 32), plates ? 132 : 122, plates ? 105 : 97)
                .cornerRadius(plates ? 6f : 0f)
                .style(GuiPattern.inset(WidgetStyle.create().layer(2)))
                .screenSpace()
                .render();
    }

    // Vanilla puts the search box + filter button 7px right of the recipe grid's centre; move them so the whole panel is centred.
    @Inject(method = "initVisuals", at = @At("TAIL"), require = 0)
    private void mya_glass_gui$centerSearchRow(CallbackInfo ci) {
        ReGlassConfig cfg = ReGlassConfig.INSTANCE;
        if (!cfg.features.enableRedesign || !cfg.features.containers) {
            return;
        }
        int xo = this.getXOrigin();
        try {
            for (java.lang.reflect.Field f : RecipeBookComponent.class.getDeclaredFields()) {
                if (!AbstractWidget.class.isAssignableFrom(f.getType())) {
                    continue;
                }
                f.setAccessible(true);
                Object o = f.get(this);
                if (o instanceof EditBox box) {
                    box.setX(xo + 17);
                    box.setWidth(82);
                } else if (o instanceof AbstractWidget w && w.getX() == xo + 110) {
                    w.setX(xo + 103);
                }
            }
        } catch (ReflectiveOperationException ignored) {
        }
    }

    @Unique
    private WidgetStyle mya_glass_gui$recipeBookStyle() {
        return WidgetStyle.create()
                .tint(0x000000, 0.18f);
    }
}

