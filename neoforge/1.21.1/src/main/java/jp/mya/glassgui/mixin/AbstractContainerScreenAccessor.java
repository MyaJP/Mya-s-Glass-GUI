package jp.mya.glassgui.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 入れ物の画面の位置と大きさを読む */
@Mixin(AbstractContainerScreen.class)
public interface AbstractContainerScreenAccessor {
    @Accessor("leftPos")
    int glass_gui$leftPos();

    @Accessor("topPos")
    int glass_gui$topPos();

    @Accessor("imageWidth")
    int glass_gui$imageWidth();

    @Accessor("imageHeight")
    int glass_gui$imageHeight();
}
