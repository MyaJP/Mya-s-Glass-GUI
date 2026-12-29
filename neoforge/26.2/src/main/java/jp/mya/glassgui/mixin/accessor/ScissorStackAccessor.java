package jp.mya.glassgui.mixin.accessor;

import net.minecraft.client.gui.navigation.ScreenRectangle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(targets = "net.minecraft.client.gui.GuiGraphicsExtractor$ScissorStack")
public interface ScissorStackAccessor {
    @Invoker("peek")
    ScreenRectangle mya_glass_gui$peek();
}
