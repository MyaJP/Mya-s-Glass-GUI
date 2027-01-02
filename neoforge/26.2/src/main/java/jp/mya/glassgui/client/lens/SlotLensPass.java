package jp.mya.glassgui.client.lens;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.resources.Identifier;
import jp.mya.glassgui.client.gui.QuadVertexBufferProvider;
import jp.mya.glassgui.mixin.accessor.GameRendererAccessor;

/** The extra GPU pass that draws {@link SlotLens} over the slots and items. */
public final class SlotLensPass {
    /** Set by the GUI renderer while it builds its draw list; run when the lens stratum is reached. */
    public static Runnable boundary;
    /** Same, for the stratum where the slot contents start. */
    public static Runnable backdropBoundary;
    /** The lens drawn at that stratum: a screen's slot lens, or the HUD hotbar's. Set by whoever asks for the stratum. */
    public static SlotLens active = SlotLens.get();

    /** How much larger the items look under the lens, as the selected tab does under the iOS one. */
    private static final float CONTENT_MAGNIFICATION = 1.12f;
    /** The lifted lens of the hotbar magnifies as much as the iOS one. */
    private static final float HOTBAR_MAGNIFICATION = 1.16f;

    private static RenderPipeline pipeline;
    private static GpuTexture copy;
    private static GpuTextureView copyView;
    private static GpuTexture backdrop;
    private static GpuTextureView backdropView;
    private static boolean haveBackdrop;
    private static GpuBuffer samplerInfo;
    private static GpuBuffer lensInfo;

    private SlotLensPass() {}

    private static void ensure(RenderTarget main) {
        if (pipeline == null) {
            pipeline = RenderPipeline.builder()
                    .withLocation(Identifier.fromNamespaceAndPath("mya_glass_gui", "pipeline/slot_lens"))
                    .withVertexShader(Identifier.fromNamespaceAndPath("mya_glass_gui", "core/blit_fullscreen"))
                    .withFragmentShader(Identifier.fromNamespaceAndPath("mya_glass_gui", "program/slot_lens"))
                    .withBindGroupLayout(BindGroupLayout.builder()
                            .withUniform("SamplerInfo", UniformType.UNIFORM_BUFFER)
                            .withUniform("LensInfo", UniformType.UNIFORM_BUFFER)
                            .withSampler("Sampler0")
                            .withSampler("Sampler1")
                            .build())
                    .withVertexBinding(0, DefaultVertexFormat.POSITION)
                    .withPrimitiveTopology(PrimitiveTopology.QUADS)
                    .withColorTargetState(ColorTargetState.DEFAULT)
                    .build();
            RenderSystem.getDevice().precompilePipeline(pipeline);
            samplerInfo = RenderSystem.getDevice().createBuffer(() -> "mya_glass_gui lens SamplerInfo", 130, 16);
            lensInfo = RenderSystem.getDevice().createBuffer(() -> "mya_glass_gui LensInfo", 130, 64);
        }
        GpuTexture source = main.getColorTexture();
        if (copy == null || copy.getWidth(0) != main.width || copy.getHeight(0) != main.height
                || copy.getFormat() != source.getFormat()) {
            closeCopy();
            copy = RenderSystem.getDevice().createTexture("mya_glass_gui lens source",
                    GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, source.getFormat(), main.width, main.height, 1, 1);
            copyView = RenderSystem.getDevice().createTextureView(copy);
            backdrop = RenderSystem.getDevice().createTexture("mya_glass_gui lens backdrop",
                    GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, source.getFormat(), main.width, main.height, 1, 1);
            backdropView = RenderSystem.getDevice().createTextureView(backdrop);
        }
    }

    /** Saves the screen as it is before the slot contents are drawn. */
    public static void captureBackdrop() {
        RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        ensure(main);
        RenderSystem.getDevice().createCommandEncoder()
                .copyTextureToTexture(main.getColorTexture(), backdrop, 0, 0, 0, 0, 0, main.width, main.height);
        haveBackdrop = true;
    }

    public static void render() {
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.gameRenderer.mainRenderTarget();
        ensure(main);
        var encoder = RenderSystem.getDevice().createCommandEncoder();
        encoder.copyTextureToTexture(main.getColorTexture(), copy, 0, 0, 0, 0, 0, main.width, main.height);

        SlotLens lens = active;
        float scale = (float) mc.getWindow().getGuiScale();
        try (var map = samplerInfo.map(false, true)) {
            Std140Builder.intoBuffer(map.data()).putVec2(main.width, main.height).putVec2(main.width, main.height);
        }
        try (var map = lensInfo.map(false, true)) {
            Std140Builder.intoBuffer(map.data())
                    .putVec4(lens.x() * scale, main.height - lens.y() * scale, lens.halfWidth() * scale, lens.halfHeight() * scale)
                    // A magnification of 0 tells the shader this is a slider thumb, which bends differently.
                    .putVec4(lens.radius() * scale, scale, lens.presence(),
                            lens == SlotLens.knob() ? 0f
                            : lens == SlotLens.hotbar() ? HOTBAR_MAGNIFICATION : CONTENT_MAGNIFICATION)
                    .putVec4(lens.targetX() * scale, main.height - lens.targetY() * scale,
                            lens.pitch() * scale, lens.pitch() * scale)
                    .putVec4(lens.motion(), lens.magnify(), lens == SlotLens.hotbar() ? 1f : 0f, 0f);
        }

        GuiRenderer guiRenderer = ((GameRendererAccessor) mc.gameRenderer).getGuiRenderer();
        GpuBuffer quad = ((QuadVertexBufferProvider) guiRenderer).getQuadVertexBuffer();
        var indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
        try (RenderPass pass = encoder.createRenderPass(() -> "mya_glass_gui slot lens", main.getColorTextureView(),
                Optional.empty(), main.useDepth ? main.getDepthTextureView() : null, OptionalDouble.empty())) {
            pass.setPipeline(pipeline);
            pass.setUniform("SamplerInfo", samplerInfo);
            pass.setUniform("LensInfo", lensInfo);
            pass.bindTexture("Sampler0", copyView, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            // Without a saved backdrop both layers read the same picture and only the backdrop bend shows.
            pass.bindTexture("Sampler1", haveBackdrop ? backdropView : copyView,
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            pass.setVertexBuffer(0, quad.slice());
            pass.setIndexBuffer(indices.getBuffer(6), indices.type());
            pass.drawIndexed(6, 1, 0, 0, 0);
        }
        haveBackdrop = false;
    }

    private static void closeCopy() {
        if (copyView != null) copyView.close();
        if (copy != null) copy.close();
        if (backdropView != null) backdropView.close();
        if (backdrop != null) backdrop.close();
        copyView = null;
        copy = null;
        backdropView = null;
        backdrop = null;
        haveBackdrop = false;
    }

    public static void close() {
        closeCopy();
        if (samplerInfo != null) samplerInfo.close();
        if (lensInfo != null) lensInfo.close();
        samplerInfo = null;
        lensInfo = null;
        pipeline = null;
    }
}
