package jp.mya.glassgui.mixin.widgets;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.List;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import jp.mya.glassgui.client.lens.LensStrata;
import jp.mya.glassgui.client.lens.SlotLensPass;

/** Remembers which stratum the slot lens goes under, and tells the renderer when its draw list gets there. */
@Mixin(GuiRenderState.class)
public abstract class GuiRenderStateMixin implements LensStrata {
    @Shadow @Final private List<?> strata;

    @Shadow public abstract void nextStratum();

    @Unique private int mya_glass_gui$lensStratum = Integer.MAX_VALUE;

    @Unique private int mya_glass_gui$backdropStratum = Integer.MAX_VALUE;

    @Override
    public void mya_glass_gui$backdropBeforeNextStratum() {
        nextStratum();
        mya_glass_gui$backdropStratum = strata.size() - 1;
    }

    @Override
    public void mya_glass_gui$lensBeforeNextStratum() {
        nextStratum();
        mya_glass_gui$lensStratum = strata.size() - 1;
    }

    @Inject(method = "reset", at = @At("HEAD"))
    private void mya_glass_gui$resetLensStratum(CallbackInfo ci) {
        mya_glass_gui$lensStratum = Integer.MAX_VALUE;
        mya_glass_gui$backdropStratum = Integer.MAX_VALUE;
    }

    /** True only while the draw list is built; text, item and sorting walks use the same traversal. */
    @Unique private boolean mya_glass_gui$meshing;

    @Inject(method = "forEachElement", at = @At("HEAD"))
    private void mya_glass_gui$meshingStarts(CallbackInfo ci) {
        mya_glass_gui$meshing = true;
    }

    @Inject(method = "forEachElement", at = @At("TAIL"))
    private void mya_glass_gui$meshingEnds(CallbackInfo ci) {
        mya_glass_gui$meshing = false;
    }

    // forEachElement only delegates; the loop over the strata is in this traverse overload.
    @WrapOperation(method = "traverse(Ljava/util/function/Consumer;Lnet/minecraft/client/renderer/state/gui/GuiRenderState$TraverseRange;)V",
            at = @At(value = "INVOKE", target = "Ljava/util/List;get(I)Ljava/lang/Object;"))
    private Object mya_glass_gui$atLensStratum(List<?> list, int index, Operation<Object> original) {
        if (mya_glass_gui$meshing && index == mya_glass_gui$backdropStratum && SlotLensPass.backdropBoundary != null) {
            SlotLensPass.backdropBoundary.run();
        }
        if (mya_glass_gui$meshing && index == mya_glass_gui$lensStratum && SlotLensPass.boundary != null) {
            SlotLensPass.boundary.run();
        }
        return original.call(list, index);
    }
}
