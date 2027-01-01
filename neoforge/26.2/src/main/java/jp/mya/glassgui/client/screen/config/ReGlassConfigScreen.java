package jp.mya.glassgui.client.screen.config;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import jp.mya.glassgui.client.LiquidGlassWidget;
import jp.mya.glassgui.client.api.ReGlassConfig;
import jp.mya.glassgui.client.api.WidgetStyle;
import jp.mya.glassgui.client.config.ReGlassSettingsIO;
import jp.mya.glassgui.client.ui.MappedSlider;

public class ReGlassConfigScreen extends Screen {
    private final Screen parent;
    private final List<PositionedWidget> positionedWidgets = new ArrayList<>();
    private LiquidGlassWidget previewCircle;
    private LiquidGlassWidget previewRounded;
    private double scrollPosition;
    private int totalListHeight;

    private record PositionedWidget(AbstractWidget widget, int y) {}

    public ReGlassConfigScreen(Screen parent) {
        super(t("ReGlass Configuration"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        super.init();
        positionedWidgets.clear();

        int listWidth = Math.min(300, this.width / 2 - 20);
        int widgetWidth = listWidth - 20;
        int widgetX = 10 + 10;
        int ctrlWidth = widgetWidth - 24; // room for the per-row reset button
        ReGlassConfig def = ReGlassConfig.newDefaults();

        int y = 5;
        int gap = 4;
        int widgetHeight = 20;

        ReGlassConfig cfg = ReGlassConfig.INSTANCE;

        addTitle("General", widgetX, y, widgetWidth);
        y += widgetHeight;

        Button enableRedesignButton = Button.builder(getEnableRedesignText(), button -> {
            cfg.features.enableRedesign = !cfg.features.enableRedesign;
            button.setMessage(getEnableRedesignText());
            this.minecraft.gui.setScreen(new ReGlassConfigScreen(this.parent));
        }).bounds(widgetX, y, ctrlWidth, widgetHeight).build();
        addPositionedWidget(enableRedesignButton, y);
        addResetButton(widgetX + ctrlWidth + 4, y, () -> cfg.features.enableRedesign = def.features.enableRedesign);
        y += widgetHeight + gap;

        Button guiPatternButton = Button.builder(getGuiPatternText(cfg.guiPattern), button -> {
            cfg.guiPattern = cfg.guiPattern == 1 ? 2 : 1;
            button.setMessage(getGuiPatternText(cfg.guiPattern));
        }).bounds(widgetX, y, ctrlWidth, widgetHeight).build();
        addPositionedWidget(guiPatternButton, y).active = cfg.features.enableRedesign;
        addResetButton(widgetX + ctrlWidth + 4, y, () -> cfg.guiPattern = def.guiPattern);
        y += widgetHeight + gap;

        Button enableButtonsButton = Button.builder(getFeatureText("Buttons", cfg.features.buttons), button -> {
            cfg.features.buttons = !cfg.features.buttons;
            button.setMessage(getFeatureText("Buttons", cfg.features.buttons));
        }).bounds(widgetX, y, ctrlWidth, widgetHeight).build();
        addPositionedWidget(enableButtonsButton, y).active = cfg.features.enableRedesign;
        addResetButton(widgetX + ctrlWidth + 4, y, () -> cfg.features.buttons = def.features.buttons);
        y += widgetHeight + gap;

        Button enableSlidersButton = Button.builder(getFeatureText("Sliders", cfg.features.sliders), button -> {
            cfg.features.sliders = !cfg.features.sliders;
            button.setMessage(getFeatureText("Sliders", cfg.features.sliders));
        }).bounds(widgetX, y, ctrlWidth, widgetHeight).build();
        addPositionedWidget(enableSlidersButton, y).active = cfg.features.enableRedesign;
        addResetButton(widgetX + ctrlWidth + 4, y, () -> cfg.features.sliders = def.features.sliders);
        y += widgetHeight + gap;

        Button enableHotbarButton = Button.builder(getFeatureText("Hotbar", cfg.features.hotbar), button -> {
            cfg.features.hotbar = !cfg.features.hotbar;
            button.setMessage(getFeatureText("Hotbar", cfg.features.hotbar));
        }).bounds(widgetX, y, ctrlWidth, widgetHeight).build();
        addPositionedWidget(enableHotbarButton, y).active = cfg.features.enableRedesign;
        addResetButton(widgetX + ctrlWidth + 4, y, () -> cfg.features.hotbar = def.features.hotbar);
        y += widgetHeight + gap;

        Button enableContainersButton = Button.builder(getFeatureText("Containers", cfg.features.containers), button -> {
            cfg.features.containers = !cfg.features.containers;
            button.setMessage(getFeatureText("Containers", cfg.features.containers));
        }).bounds(widgetX, y, ctrlWidth, widgetHeight).build();
        addPositionedWidget(enableContainersButton, y).active = cfg.features.enableRedesign;
        addResetButton(widgetX + ctrlWidth + 4, y, () -> cfg.features.containers = def.features.containers);
        y += widgetHeight + gap;

        Button containerTextPanelsButton = Button.builder(getFeatureText("Container Text Panels", cfg.features.containerTextPanels), button -> {
            cfg.features.containerTextPanels = !cfg.features.containerTextPanels;
            button.setMessage(getFeatureText("Container Text Panels", cfg.features.containerTextPanels));
        }).bounds(widgetX, y, ctrlWidth, widgetHeight).build();
        addPositionedWidget(containerTextPanelsButton, y).active = cfg.features.enableRedesign && cfg.features.containers;
        addResetButton(widgetX + ctrlWidth + 4, y, () -> cfg.features.containerTextPanels = def.features.containerTextPanels);
        y += widgetHeight + gap;

        Button cancelDarkeningButton = Button.builder(getFeatureText("Cancel Screen Darkening", cfg.features.cancelScreenDarkening), button -> {
            cfg.features.cancelScreenDarkening = !cfg.features.cancelScreenDarkening;
            button.setMessage(getFeatureText("Cancel Screen Darkening", cfg.features.cancelScreenDarkening));
        }).bounds(widgetX, y, ctrlWidth, widgetHeight).build();
        addPositionedWidget(cancelDarkeningButton, y).active = cfg.features.enableRedesign;
        addResetButton(widgetX + ctrlWidth + 4, y, () -> cfg.features.cancelScreenDarkening = def.features.cancelScreenDarkening);
        y += widgetHeight + gap * 2;

        addTitle("Appearance", widgetX, y, widgetWidth);
        y += widgetHeight;

        addSlider(MappedSlider.floatSlider(widgetX, y, ctrlWidth, widgetHeight, t("Tint Alpha"), 0f, 1f, cfg.defaultTintAlpha, v -> cfg.defaultTintAlpha = v.floatValue()), y).active = cfg.features.enableRedesign;
        addResetButton(widgetX + ctrlWidth + 4, y, () -> cfg.defaultTintAlpha = def.defaultTintAlpha);
        y += widgetHeight + gap;
        addSlider(MappedSlider.intSlider(widgetX, y, ctrlWidth, widgetHeight, t("Blur Radius"), 0, 32, cfg.defaultBlurRadius, v -> cfg.defaultBlurRadius = v), y).active = cfg.features.enableRedesign;
        addResetButton(widgetX + ctrlWidth + 4, y, () -> cfg.defaultBlurRadius = def.defaultBlurRadius);
        y += widgetHeight + gap;
        addSlider(MappedSlider.floatSlider(widgetX, y, ctrlWidth, widgetHeight, t("Smoothing"), -0.02f, 0.02f, cfg.defaultSmoothing, v -> cfg.defaultSmoothing = v.floatValue()), y).active = cfg.features.enableRedesign;
        addResetButton(widgetX + ctrlWidth + 4, y, () -> cfg.defaultSmoothing = def.defaultSmoothing);
        y += widgetHeight + gap;
        addSlider(MappedSlider.intSlider(widgetX, y, ctrlWidth, widgetHeight, t("Default Layer"), 0, 15, cfg.defaultLayer, v -> cfg.defaultLayer = v), y).active = cfg.features.enableRedesign;
        addResetButton(widgetX + ctrlWidth + 4, y, () -> cfg.defaultLayer = def.defaultLayer);
        y += widgetHeight + gap * 2;

        addTitle("Shadow", widgetX, y, widgetWidth);
        y += widgetHeight;

        addSlider(MappedSlider.floatSlider(widgetX, y, ctrlWidth, widgetHeight, t("Shadow Expand"), 0f, 100f, cfg.defaultShadowExpand, v -> cfg.defaultShadowExpand = v.floatValue()), y).active = cfg.features.enableRedesign;
        addResetButton(widgetX + ctrlWidth + 4, y, () -> cfg.defaultShadowExpand = def.defaultShadowExpand);
        y += widgetHeight + gap;
        addSlider(MappedSlider.floatSlider(widgetX, y, ctrlWidth, widgetHeight, t("Shadow Factor"), 0f, 1f, cfg.defaultShadowFactor, v -> cfg.defaultShadowFactor = v.floatValue()), y).active = cfg.features.enableRedesign;
        addResetButton(widgetX + ctrlWidth + 4, y, () -> cfg.defaultShadowFactor = def.defaultShadowFactor);
        y += widgetHeight + gap;
        addSlider(MappedSlider.floatSlider(widgetX, y, ctrlWidth, widgetHeight, t("Shadow Offset Y"), -10f, 10f, cfg.defaultShadowOffsetY, v -> cfg.defaultShadowOffsetY = v.floatValue()), y).active = cfg.features.enableRedesign;
        addResetButton(widgetX + ctrlWidth + 4, y, () -> cfg.defaultShadowOffsetY = def.defaultShadowOffsetY);
        y += widgetHeight + gap * 2;

        addTitle("Refraction", widgetX, y, widgetWidth);
        y += widgetHeight;

        addSlider(MappedSlider.floatSlider(widgetX, y, ctrlWidth, widgetHeight, t("Refraction Thickness"), 1f, 60f, cfg.defaultRefThickness, v -> cfg.defaultRefThickness = v.floatValue()), y).active = cfg.features.enableRedesign;
        addResetButton(widgetX + ctrlWidth + 4, y, () -> cfg.defaultRefThickness = def.defaultRefThickness);
        y += widgetHeight + gap;
        addSlider(MappedSlider.floatSlider(widgetX, y, ctrlWidth, widgetHeight, t("Refraction Factor"), 1.0f, 2.5f, cfg.defaultRefFactor, v -> cfg.defaultRefFactor = v.floatValue()), y).active = cfg.features.enableRedesign;
        addResetButton(widgetX + ctrlWidth + 4, y, () -> cfg.defaultRefFactor = def.defaultRefFactor);
        y += widgetHeight + gap;
        addSlider(MappedSlider.floatSlider(widgetX, y, ctrlWidth, widgetHeight, t("Fresnel Range"), 0f, 60f, cfg.defaultRefFresnelRange, v -> cfg.defaultRefFresnelRange = v.floatValue()), y).active = cfg.features.enableRedesign;
        addResetButton(widgetX + ctrlWidth + 4, y, () -> cfg.defaultRefFresnelRange = def.defaultRefFresnelRange);
        y += widgetHeight + gap;
        addSlider(MappedSlider.floatSlider(widgetX, y, ctrlWidth, widgetHeight, t("Fresnel Hardness"), 0f, 100f, cfg.defaultRefFresnelHardness, v -> cfg.defaultRefFresnelHardness = v.floatValue()), y).active = cfg.features.enableRedesign;
        addResetButton(widgetX + ctrlWidth + 4, y, () -> cfg.defaultRefFresnelHardness = def.defaultRefFresnelHardness);
        y += widgetHeight + gap;
        addSlider(MappedSlider.floatSlider(widgetX, y, ctrlWidth, widgetHeight, t("Fresnel Factor"), 0f, 100f, cfg.defaultRefFresnelFactor, v -> cfg.defaultRefFresnelFactor = v.floatValue()), y).active = cfg.features.enableRedesign;
        addResetButton(widgetX + ctrlWidth + 4, y, () -> cfg.defaultRefFresnelFactor = def.defaultRefFresnelFactor);
        y += widgetHeight + gap * 2;

        addTitle("Glare", widgetX, y, widgetWidth);
        y += widgetHeight;

        addSlider(MappedSlider.floatSlider(widgetX, y, ctrlWidth, widgetHeight, t("Glare Range"), 0f, 60f, cfg.defaultGlareRange, v -> cfg.defaultGlareRange = v.floatValue()), y).active = cfg.features.enableRedesign;
        addResetButton(widgetX + ctrlWidth + 4, y, () -> cfg.defaultGlareRange = def.defaultGlareRange);
        y += widgetHeight + gap;
        addSlider(MappedSlider.floatSlider(widgetX, y, ctrlWidth, widgetHeight, t("Glare Factor"), 0f, 100f, cfg.defaultGlareFactor, v -> cfg.defaultGlareFactor = v.floatValue()), y).active = cfg.features.enableRedesign;
        addResetButton(widgetX + ctrlWidth + 4, y, () -> cfg.defaultGlareFactor = def.defaultGlareFactor);
        y += widgetHeight + gap * 2;

        addTitle("Interactions", widgetX, y, widgetWidth);
        y += widgetHeight;

        addSlider(MappedSlider.floatSlider(widgetX, y, ctrlWidth, widgetHeight, t("Hover Scale (px)"), 0f, 6f, cfg.hoverScalePx, v -> cfg.hoverScalePx = v.floatValue()), y).active = cfg.features.enableRedesign;
        addResetButton(widgetX + ctrlWidth + 4, y, () -> cfg.hoverScalePx = def.hoverScalePx);
        y += widgetHeight + gap;
        addSlider(MappedSlider.floatSlider(widgetX, y, ctrlWidth, widgetHeight, t("Press Flex (px)"), 0f, 8f, cfg.focusScalePx, v -> cfg.focusScalePx = v.floatValue()), y).active = cfg.features.enableRedesign;
        addResetButton(widgetX + ctrlWidth + 4, y, () -> cfg.focusScalePx = def.focusScalePx);
        y += widgetHeight + gap;
        addSlider(MappedSlider.floatSlider(widgetX, y, ctrlWidth, widgetHeight, t("Press Rim Width (px)"), 0f, 6f, cfg.focusBorderWidthPx, v -> cfg.focusBorderWidthPx = v.floatValue()), y).active = cfg.features.enableRedesign;
        addResetButton(widgetX + ctrlWidth + 4, y, () -> cfg.focusBorderWidthPx = def.focusBorderWidthPx);
        y += widgetHeight + gap;
        addSlider(MappedSlider.floatSlider(widgetX, y, ctrlWidth, widgetHeight, t("Press Light Strength"), 0f, 1f, cfg.focusBorderIntensity, v -> cfg.focusBorderIntensity = v.floatValue()), y).active = cfg.features.enableRedesign;
        addResetButton(widgetX + ctrlWidth + 4, y, () -> cfg.focusBorderIntensity = def.focusBorderIntensity);
        y += widgetHeight + gap;
        addSlider(MappedSlider.floatSlider(widgetX, y, ctrlWidth, widgetHeight, t("Press Response Speed"), 0f, 4f, cfg.focusBorderSpeed, v -> cfg.focusBorderSpeed = v.floatValue()), y).active = cfg.features.enableRedesign;
        addResetButton(widgetX + ctrlWidth + 4, y, () -> cfg.focusBorderSpeed = def.focusBorderSpeed);
        y += widgetHeight + gap * 2;

        addTitle("Glass Style", widgetX, y, widgetWidth);
        y += widgetHeight;

        Button glassStyleButton = Button.builder(getGlassStyleText(cfg.glassStyle), button -> {
            cfg.glassStyle = (cfg.glassStyle + 1) % 3;
            button.setMessage(getGlassStyleText(cfg.glassStyle));
        }).bounds(widgetX, y, ctrlWidth, widgetHeight).build();
        addPositionedWidget(glassStyleButton, y).active = cfg.features.enableRedesign;
        addResetButton(widgetX + ctrlWidth + 4, y, () -> cfg.glassStyle = def.glassStyle);
        y += widgetHeight + gap * 2;

        addTitle("Debug", widgetX, y, widgetWidth);
        y += widgetHeight;

        Button pixelatedGridButton = Button.builder(getFeatureText("Pixelated Grid", cfg.features.pixelatedGrid), button -> {
            cfg.features.pixelatedGrid = !cfg.features.pixelatedGrid;
            button.setMessage(getFeatureText("Pixelated Grid", cfg.features.pixelatedGrid));
        }).bounds(widgetX, y, ctrlWidth, widgetHeight).build();
        addPositionedWidget(pixelatedGridButton, y).active = cfg.features.enableRedesign;
        addResetButton(widgetX + ctrlWidth + 4, y, () -> cfg.features.pixelatedGrid = def.features.pixelatedGrid);
        y += widgetHeight + gap;

        addSlider(MappedSlider.floatSlider(widgetX, y, ctrlWidth, widgetHeight, t("Grid Size"), 1f, 32f, cfg.pixelatedGridSize, v -> cfg.pixelatedGridSize = v.floatValue()), y).active = cfg.features.enableRedesign;
        addResetButton(widgetX + ctrlWidth + 4, y, () -> cfg.pixelatedGridSize = def.pixelatedGridSize);
        y += widgetHeight + gap;
        addSlider(MappedSlider.intSlider(widgetX, y, ctrlWidth, widgetHeight, t("Debug Step"), 0, 9, Math.round(cfg.debugStep), v -> cfg.debugStep = v.floatValue()), y).active = cfg.features.enableRedesign;
        addResetButton(widgetX + ctrlWidth + 4, y, () -> cfg.debugStep = def.debugStep);
        y += widgetHeight + gap;

        this.totalListHeight = y;

        addRenderableWidget(Button.builder(t("Reset All"), b -> {
            ReGlassSettingsIO.apply(new ReGlassSettingsIO.Data());
            cfg.defaultLayer = def.defaultLayer;
            cfg.debugStep = def.debugStep;
            if (this.minecraft != null) {
                this.minecraft.gui.setScreen(new ReGlassConfigScreen(this.parent));
            }
        }).bounds(this.width / 2 - 100, this.height - 28, 98, 20).build());

        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose()).bounds(this.width / 2 + 2, this.height - 28, 98, 20).build());

        int previewX = this.width / 2 + 20;
        int previewY = this.height / 2 - 50;

        WidgetStyle s1 = WidgetStyle.create().tint(0xFFFFFF, Math.min(1f, Math.max(0f, cfg.defaultTintAlpha))).blurRadius(cfg.defaultBlurRadius)
                .shadow(cfg.defaultShadowExpand, cfg.defaultShadowFactor, cfg.defaultShadowOffsetX, cfg.defaultShadowOffsetY)
                .shadowColor(cfg.defaultShadowColor, cfg.defaultShadowColorAlpha)
                .refractionThickness(cfg.defaultRefThickness).refractionFactor(cfg.defaultRefFactor).refractionDispersion(cfg.defaultRefDispersion)
                .fresnelRange(cfg.defaultRefFresnelRange).fresnelHardness(cfg.defaultRefFresnelHardness).fresnelFactor(cfg.defaultRefFresnelFactor)
                .glareRange(cfg.defaultGlareRange).glareHardness(cfg.defaultGlareHardness).glareConvergence(cfg.defaultGlareConvergence)
                .glareOppositeFactor(cfg.defaultGlareOppositeFactor).glareFactor(cfg.defaultGlareFactor).glareAngleRad(cfg.defaultGlareAngleRad)
                .layer(1);

        previewCircle = addRenderableWidget(new LiquidGlassWidget(previewX + 40, previewY, 100, 100, s1).setCornerRadiusPx(50f));

        WidgetStyle s2 = WidgetStyle.create().tint(cfg.defaultTintColor, cfg.defaultTintAlpha).blurRadius(cfg.defaultBlurRadius)
                .shadow(cfg.defaultShadowExpand, cfg.defaultShadowFactor, cfg.defaultShadowOffsetX, cfg.defaultShadowOffsetY)
                .shadowColor(cfg.defaultShadowColor, cfg.defaultShadowColorAlpha)
                .layer(0);

        previewRounded = addRenderableWidget(new LiquidGlassWidget(previewX + 20, previewY + 120, 140, 60, s2).setCornerRadiusPx(16f));
    }

    /** Translatable label; the key is derived from the English label (e.g. "Tint Alpha" -> mya_glass_gui.config.tint_alpha). */
    private static Component t(String en) {
        String slug = en.toLowerCase().replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
        return Component.translatable("mya_glass_gui.config." + slug);
    }

    private void rebuildKeepingScroll() {
        if (this.minecraft == null) return;
        ReGlassConfigScreen next = new ReGlassConfigScreen(this.parent);
        next.scrollPosition = this.scrollPosition;
        this.minecraft.gui.setScreen(next);
    }

    private void addResetButton(int x, int y, Runnable reset) {
        Button b = Button.builder(Component.literal("\u21BA"), button -> {
            reset.run();
            rebuildKeepingScroll();
        }).bounds(x, y, 20, 20).build();
        addPositionedWidget(b, y);
    }

    private Component getEnableRedesignText() {
        return Component.empty().append(t("ReGlass Redesign")).append(": ").append(ReGlassConfig.INSTANCE.features.enableRedesign ? Component.translatable("options.on") : Component.translatable("options.off"));
    }

    private static Component getGuiPatternText(int pattern) {
        return Component.empty().append(t("GUI Pattern")).append(": ").append(t("Pattern " + pattern));
    }

    private static Component getGlassStyleText(int style) {
        String name = style == 1 ? "Clear" : (style == 2 ? "Tinted" : "Regular");
        return Component.empty().append(t("Glass")).append(": ").append(t(name));
    }

    private Component getFeatureText(String feature, boolean enabled) {
        return Component.empty().append(t(feature)).append(": ").append(enabled ? Component.translatable("options.on") : Component.translatable("options.off"));
    }

    private <T extends AbstractWidget> T addPositionedWidget(T widget, int y) {
        positionedWidgets.add(new PositionedWidget(widget, y));
        return addRenderableWidget(widget);
    }

    private MappedSlider addSlider(MappedSlider slider, int y) {
        return addPositionedWidget(slider, y);
    }

    private void addTitle(String title, int x, int y, int width) {
        addPositionedWidget(new TitleWidget(x, y, width, 20, t(title)), y);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        int listTop = 32;
        int listBottom = this.height - 32;

        for (PositionedWidget pw : positionedWidgets) {
            pw.widget.setY(pw.y() + listTop - (int) this.scrollPosition);
            if (pw.widget() instanceof TitleWidget tw) {
                tw.visible = (pw.widget.getY() >= listTop && (pw.widget.getY() + 20) <= listBottom);
            } else {
                pw.widget.visible = (pw.widget.getY() >= listTop && (pw.widget.getY() + pw.widget.getHeight()) <= listBottom);
            }
        }

        super.extractRenderState(context, mouseX, mouseY, delta);

        context.centeredText(this.font, t("ReGlass Config (Scrollable)"), this.width / 2, 15, 0xFFFFFFFF);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        int listHeight = (this.height - 32) - 32;
        int maxScroll = Math.max(0, this.totalListHeight - listHeight);
        if (maxScroll > 0) {
            this.scrollPosition -= verticalAmount * 10;
            this.scrollPosition = Mth.clamp(this.scrollPosition, 0, maxScroll);
            return true;
        }
        return false;
    }

    @Override
    public void onClose() {
        ReGlassSettingsIO.saveFromMemory();
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(this.parent);
        }
    }

    private class TitleWidget extends AbstractWidget {
        public TitleWidget(int x, int y, int width, int height, Component message) {
            super(x, y, width, height, message);
        }

        @Override
        public void extractWidgetRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
            if (this.visible) {
                context.centeredText(ReGlassConfigScreen.this.font, this.getMessage(), this.getX() + this.getWidth() / 2, this.getY() + (this.getHeight() - 8) / 2, 0xFFFFFF);
            }
        }

        @Override
        public boolean isMouseOver(double mouseX, double mouseY) {
            return false;
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput builder) {}
    }
}
