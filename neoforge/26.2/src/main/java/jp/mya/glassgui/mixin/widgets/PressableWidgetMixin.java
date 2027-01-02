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
import jp.mya.glassgui.client.runtime.PendingPress;
import jp.mya.glassgui.client.runtime.PlatformInput;
import jp.mya.glassgui.client.api.ReGlassApi;
import jp.mya.glassgui.client.api.ReGlassConfig;
import jp.mya.glassgui.client.api.WidgetStyle;
import jp.mya.glassgui.client.settings.RowWidgets;

@Mixin(AbstractButton.class)
public abstract class PressableWidgetMixin extends AbstractWidget {
    protected PressableWidgetMixin(int x, int y, int width, int height, Component message) {
        super(x, y, width, height, message);
    }

    @Unique
    private static boolean mya_glass_gui$enabled() {
        return ReGlassConfig.INSTANCE.features.enableRedesign && ReGlassConfig.INSTANCE.features.buttons;
    }

    // Acts on release: press here, then the release is delivered by PendingPress.
    @Override
    public boolean mouseClicked(MouseButtonEvent click, boolean isDouble) {
        if (!mya_glass_gui$enabled()) {
            PendingPress.clear();
            return super.mouseClicked(click, isDouble);
        }
        if (!active || !visible || !isValidClickButton(click.buttonInfo()) || !isMouseOver(click.x(), click.y())) {
            return false;
        }
        PendingPress.start(this, click.button(), release -> {
            playDownSound(Minecraft.getInstance().getSoundManager());
            onClick(release, isDouble);
        });
        return true;
    }

    /** Whether this button is being held, for the pressed look. */
    @Unique
    private boolean mya_glass_gui$isHeld() {
        return PendingPress.isFor(this) && mya_glass_gui$enabled() && active && visible
                && PlatformInput.isWindowFocused() && PlatformInput.isMouseButtonDown(PlatformInput.LEFT_MOUSE_BUTTON);
    }

    // The settings screen draws this button as a row of its own.
    @Inject(method = "extractWidgetRenderState", at = @At("HEAD"), cancellable = true)
    private void mya_glass_gui$hideRowButton(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (RowWidgets.contains(this)) {
            ci.cancel();
        }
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
