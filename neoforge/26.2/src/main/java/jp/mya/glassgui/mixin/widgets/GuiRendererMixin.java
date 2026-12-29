package jp.mya.glassgui.mixin.widgets;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.systems.RenderSystem;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.util.List;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.lwjgl.system.MemoryStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import jp.mya.glassgui.client.gui.QuadVertexBufferProvider;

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
    }

    @Unique
    public GpuBuffer getQuadVertexBuffer() {
        return this.mya_glass_gui$quadVertexBuffer;
    }
}
