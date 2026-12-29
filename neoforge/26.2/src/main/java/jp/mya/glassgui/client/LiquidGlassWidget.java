package jp.mya.glassgui.client;

import jp.mya.glassgui.client.runtime.PlatformInput;

import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;
import jp.mya.glassgui.client.api.ReGlassApi;
import jp.mya.glassgui.client.api.WidgetStyle;

public class LiquidGlassWidget extends AbstractWidget {
    private float cornerRadiusPx;
    private boolean moveable;
    private boolean dragging;
    private int dragOffsetX;
    private int dragOffsetY;
    public WidgetStyle style = new WidgetStyle();

    public LiquidGlassWidget(int x, int y, int width, int height, WidgetStyle style) {
        super(x, y, width, height, Component.empty());
        this.cornerRadiusPx = 0.5f * Math.min(width, height);
        if (style != null) this.style = style;
    }

    public LiquidGlassWidget setCornerRadiusPx(float radiusPx) {
        this.cornerRadiusPx = Math.max(0f, radiusPx);
        return this;
    }

    public LiquidGlassWidget setMoveable(boolean moveable) {
        this.moveable = moveable;
        return this;
    }

    @Override
    public void extractWidgetRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        ReGlassApi.create(context).fromWidget(this).cornerRadius(cornerRadiusPx).style(this.style).render();
        LiquidGlassUniforms.get().tryApplyBlur(context);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent click, boolean isDouble) {
        if (!this.moveable) return super.mouseClicked(click, isDouble);
        if (click.button() == PlatformInput.LEFT_MOUSE_BUTTON && click.x() >= this.getX() && click.x() < this.getX() + this.getWidth() && click.y() >= this.getY() && click.y() < this.getY() + this.getHeight()) {
            this.dragging = true;
            this.dragOffsetX = (int) (click.x() - this.getX());
            this.dragOffsetY = (int) (click.y() - this.getY());
            return true;
        }
        return super.mouseClicked(click, isDouble);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent click, double offsetX, double offsetY) {
        if (this.dragging && click.button() == PlatformInput.LEFT_MOUSE_BUTTON) {
            int newX = (int) (click.x() - this.dragOffsetX);
            int newY = (int) (click.y() - this.dragOffsetY);
            this.setX(newX);
            this.setY(newY);
            return true;
        }
        return super.mouseDragged(click, offsetX, offsetY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent click) {
        if (this.dragging && click.button() == PlatformInput.LEFT_MOUSE_BUTTON) {
            this.dragging = false;
        }

        return super.mouseReleased(click);
    }

    @Override protected void updateWidgetNarration(NarrationElementOutput builder) {}
}
