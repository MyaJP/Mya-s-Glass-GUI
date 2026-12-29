package jp.mya.glassgui.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Implemented by AbstractContainerScreenMixin so ScreenMixin can draw the glass plates before the screen background. */
public interface ContainerPlates {
    void mya_glass_gui$drawPlates(GuiGraphicsExtractor context);
}
