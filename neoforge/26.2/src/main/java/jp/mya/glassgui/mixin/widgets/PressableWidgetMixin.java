package jp.mya.glassgui.mixin.widgets;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import jp.mya.glassgui.client.GuiPattern;
import jp.mya.glassgui.client.runtime.PlatformInput;
import jp.mya.glassgui.client.api.ReGlassApi;
import jp.mya.glassgui.client.api.ReGlassConfig;
import jp.mya.glassgui.client.api.WidgetStyle;

@Mixin(AbstractButton.class)
public abstract class PressableWidgetMixin extends AbstractWidget {
    @Unique
    private int mya_glass_gui$pressedButton = -1;
    @Unique
    private boolean mya_glass_gui$doubleClick;
    @Unique
    private Object mya_glass_gui$pressedScreen;

    protected PressableWidgetMixin(int x, int y, int width, int height, Component message) {
        super(x, y, width, height, message);
    }

    @Unique
    private static boolean mya_glass_gui$enabled() {
        return ReGlassConfig.INSTANCE.features.enableRedesign && ReGlassConfig.INSTANCE.features.buttons;
    }

    @Unique
    private static Object mya_glass_gui$currentScreen() {
        return Minecraft.getInstance().gui.screen();
    }

    @Unique
    private void mya_glass_gui$cancelPress() {
        mya_glass_gui$pressedButton = -1;
        mya_glass_gui$pressedScreen = null;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent click, boolean isDouble) {
        if (!mya_glass_gui$enabled()) {
            mya_glass_gui$cancelPress();
            return super.mouseClicked(click, isDouble);
        }
        boolean validButton = isValidClickButton(click.buttonInfo());
        if (!active || !visible || !validButton || !isMouseOver(click.x(), click.y())) {
            return false;
        }
        mya_glass_gui$pressedButton = click.button();
        mya_glass_gui$doubleClick = isDouble;
        mya_glass_gui$pressedScreen = mya_glass_gui$currentScreen();
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent click) {
        if (mya_glass_gui$pressedButton == -1) {
            return super.mouseReleased(click);
        }
        if (click.button() != mya_glass_gui$pressedButton) {
            return false;
        }
        boolean activate = mya_glass_gui$enabled() && active && visible
                && mya_glass_gui$pressedScreen == mya_glass_gui$currentScreen() && isMouseOver(click.x(), click.y());
        boolean isDouble = mya_glass_gui$doubleClick;
        mya_glass_gui$cancelPress();
        if (activate) {
            playDownSound(Minecraft.getInstance().getSoundManager());
            onClick(click, isDouble);
        }
        return true;
    }

    @Override
    public void setFocused(boolean focused) {
        super.setFocused(focused);
        if (!focused) {
            mya_glass_gui$cancelPress();
        }
    }

    @Unique
    private boolean mya_glass_gui$isHeld() {
        if (mya_glass_gui$pressedButton == -1) {
            return false;
        }
        // Clear a press if its release was lost while changing screens or window focus.
        if (!mya_glass_gui$enabled() || !active || !visible || mya_glass_gui$pressedScreen != mya_glass_gui$currentScreen()
                || !PlatformInput.isWindowFocused()
                || !PlatformInput.isMouseButtonDown(mya_glass_gui$pressedButton)) {
            mya_glass_gui$cancelPress();
            return false;
        }
        return true;
    }

    @Inject(method = "extractDefaultSprite", at = @At("HEAD"), cancellable = true)
    private void mya_glass_gui$renderButton(GuiGraphicsExtractor context, CallbackInfo ci) {
        boolean held = mya_glass_gui$isHeld();
        if (!mya_glass_gui$enabled()) {
            return;
        }
        boolean hovered = active && (isHovered() || isFocused());
        boolean tradeRow = ReGlassConfig.INSTANCE.features.containers && width >= 80 && width <= 100 && height == 20;
        // Vanilla centres an offer row's contents 9px below the button top, so its 18px surface starts at the top.
        boolean offerRow = tradeRow && ((Object) this).getClass().getEnclosingClass() == MerchantScreen.class;
        // Pattern 2: the villager's trade rows are flat wells like the slots (no glass on the glass plate);
        // glass appears only on the row under the cursor or the selected one.
        if (offerRow && !GuiPattern.plates()) {
            ReGlassApi.create(context).dimensions(getX(), getY(), width, height - 2)
                    .cornerRadius(6)
                    .style(WidgetStyle.create().well().layer(2).smoothing(0f).shadowColor(0x000000, 0f))
                    .render();
            if (hovered) {
                ReGlassApi.create(context).dimensions(getX(), getY(), width, height - 2)
                        .cornerRadius(6)
                        .style(WidgetStyle.lens().layer(3))
                        .render();
            }
            ci.cancel();
            return;
        }
        // Buttons are capsules (square ones become circles). Offer rows are a stacked list, so they keep
        // small corners and the 2px gap; the size test alone would also catch ordinary 98x20 buttons.
        int glassHeight = height - (offerRow ? 2 : 0);
        ReGlassApi.create(context).fromWidget(this).text(null)
                .position(getX(), getY())
                .size(width, glassHeight)
                .cornerRadius(offerRow ? 6f : 0.5f * Math.min(width, glassHeight))
                .hover(hovered ? 1f : 0f)
                .focus(held && isHovered() ? 1f : 0f)
                .style(WidgetStyle.create().tint(active ? 0xFFFFFFFF : 0xFF000000, active ? 0f : 0.4f))
                .render();
        ci.cancel();
    }
}
