package jp.mya.glassgui.mixin.widgets;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.lwjgl.system.MemoryStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import jp.mya.glassgui.client.gui.QuadVertexBufferProvider;
import jp.mya.glassgui.client.lens.SlotLensPass;

@Mixin(GuiRenderer.class)
public class GuiRendererMixin implements QuadVertexBufferProvider {
    @Unique
    private GpuBuffer mya_glass_gui$quadVertexBuffer;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void mya_glass_gui$onInit(GuiRenderState state, net.minecraft.client.renderer.feature.FeatureRenderDispatcher dispatcher, List specialElementRenderers, CallbackInfo ci) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer byteBuffer = stack.malloc(4 * 3 * 4);
            FloatBuffer floatBuffer = byteBuffer.asFloatBuffer();
            floatBuffer.put(new float[]{
                -1.0f, -1.0f, 0.0f,
                 1.0f, -1.0f, 0.0f,
                 1.0f,  1.0f, 0.0f,
                -1.0f,  1.0f, 0.0f
            });
            byteBuffer.rewind();
            this.mya_glass_gui$quadVertexBuffer = RenderSystem.getDevice().createBuffer(() -> "mya_glass_gui_quad_vbo", 32, byteBuffer);
        }
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void mya_glass_gui$onClose(CallbackInfo ci) {
        if (this.mya_glass_gui$quadVertexBuffer != null) {
            this.mya_glass_gui$quadVertexBuffer.close();
        }
        SlotLensPass.close();
    }

    @Shadow @Final private List<?> draws;

    @Shadow private RenderPipeline previousPipeline;

    /** Index of the first draw above the slot lens, or -1 when there is no lens this frame. */
    @Unique
    private int mya_glass_gui$lensDraw = -1;

    /** Index of the first draw of the slot contents, or -1: what is below it is the lens's backdrop layer. */
    @Unique
    private int mya_glass_gui$backdropDraw = -1;

    @Inject(method = "prepare", at = @At("HEAD"))
    private void mya_glass_gui$watchForLens(CallbackInfo ci) {
        this.mya_glass_gui$lensDraw = -1;
        this.mya_glass_gui$backdropDraw = -1;
        SlotLensPass.backdropBoundary = () -> {
            this.mya_glass_gui$backdropDraw = this.draws.size();
            this.previousPipeline = null;
        };
        SlotLensPass.boundary = () -> {
            this.mya_glass_gui$lensDraw = this.draws.size();
            this.previousPipeline = null; // later elements must not join a draw below the lens
        };
    }

    @WrapOperation(method = "draw", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/render/GuiRenderer;executeDrawRange(Ljava/util/function/Supplier;Lcom/mojang/blaze3d/pipeline/RenderTarget;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;II)V"))
    private void mya_glass_gui$drawLensBetween(GuiRenderer self, Supplier<String> name, RenderTarget target, GpuBufferSlice transforms,
                                               int start, int end, Operation<Void> original) {
        int drawn = start;
        int backdrop = this.mya_glass_gui$backdropDraw;
        if (mya_glass_gui$inRange(backdrop, drawn, end)) {
            this.mya_glass_gui$backdropDraw = -1;
            if (backdrop > drawn) original.call(self, name, target, transforms, drawn, backdrop);
            SlotLensPass.captureBackdrop();
            drawn = backdrop;
        }
        int lens = this.mya_glass_gui$lensDraw;
        if (mya_glass_gui$inRange(lens, drawn, end)) {
            this.mya_glass_gui$lensDraw = -1;
            if (lens > drawn) original.call(self, name, target, transforms, drawn, lens);
            SlotLensPass.render();
            drawn = lens;
        }
        if (drawn == start || end > drawn) original.call(self, name, target, transforms, drawn, end);
    }

    /** A boundary at the very end of the pre-blur range belongs to the range after the blur. */
    @Unique
    private boolean mya_glass_gui$inRange(int at, int start, int end) {
        return at >= start && at <= end && !(at == end && end < this.draws.size());
    }

    @Unique
    public GpuBuffer getQuadVertexBuffer() {
        return this.mya_glass_gui$quadVertexBuffer;
    }
}
