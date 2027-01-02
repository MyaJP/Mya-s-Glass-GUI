package jp.mya.glassgui.mixin.widgets;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import jp.mya.glassgui.client.LiquidGlassUniforms;
import jp.mya.glassgui.client.api.ReGlassApi;
import jp.mya.glassgui.client.api.ReGlassConfig;
import jp.mya.glassgui.client.api.WidgetStyle;
import jp.mya.glassgui.client.settings.RowWidgets;
import jp.mya.glassgui.mixin.accessor.SliderWidgetAccessor;

@Mixin(AbstractSliderButton.class)
public abstract class SliderWidgetMixin extends AbstractWidget {

    @Unique
    WidgetStyle knobStyle = new WidgetStyle().smoothing(-0.005f).tint(0x000000, 0.1f);
    @Unique
    private double mya_glass_gui$knobValue = Double.NaN;

    public SliderWidgetMixin(int x, int y, int width, int height, Component message) {
        super(x, y, width, height, message);
    }

    @Inject(method = "extractWidgetRenderState", at = @At("HEAD"), cancellable = true)
    private void onRenderWidget(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        // The settings screen draws this slider as a row of its own.
        if (RowWidgets.contains(this)) {
            ci.cancel();
            return;
        }
        if (!ReGlassConfig.INSTANCE.features.enableRedesign || !ReGlassConfig.INSTANCE.features.sliders) {
            return;
        }

        ci.cancel();

        // Ease the value, not the screen position: when the window is resized the slider moves and the knob
        // has to move with it at once instead of gliding in from where the slider used to be.
        double value = ((SliderWidgetAccessor) this).getValue();
        if (Double.isNaN(this.mya_glass_gui$knobValue)) {
            this.mya_glass_gui$knobValue = value;
        }
        double deltaTicks = Minecraft.getInstance().getDeltaTracker().getRealtimeDeltaTicks();
        double deltaSeconds = deltaTicks / 20.0;
        double alpha = 1.0 - Math.exp(-deltaSeconds / 0.08);
        if (alpha < 0.0) alpha = 0.0;
        if (alpha > 1.0) alpha = 1.0;
        this.mya_glass_gui$knobValue += (value - this.mya_glass_gui$knobValue) * alpha;

        int knobX = (int)Math.round(this.getX() + this.mya_glass_gui$knobValue * (this.getWidth() - 4));
        boolean hoveredBg = this.isMouseOver(mouseX, mouseY);
        boolean knobHovered = mouseX >= knobX && mouseX < knobX + 4 && mouseY >= getY() && mouseY < getY() + getHeight();
        boolean focus = this.isFocused();

        ReGlassApi.create(context).fromWidget(this).cornerRadius(0.5f * Math.min(getWidth(), getHeight())).hover(hoveredBg ? 1f : 0f).focus(focus ? 1f : 0f).render();
        ReGlassApi.create(context)
                .size(4, getHeight())
                .cornerRadius(2f)
                .position(knobX, getY())
                .style(knobStyle)
                .hover(knobHovered ? 1f : 0f)
                .focus(focus ? 1f : 0f)
                .render();

        LiquidGlassUniforms.get().tryApplyBlur(context);

        Font font = Minecraft.getInstance().font;
        int color = this.active ? 0xFFFFFF : 0xA0A0A0;
        int finalColor = color | Mth.ceil(this.alpha * 255.0f) << 24;

        context.centeredText(font, this.getMessage(), this.getX() + this.getWidth() / 2, this.getY() + (this.getHeight() - 8) / 2, finalColor);
    }
}

