package jp.mya.glassgui.mixin.widgets;

import jp.mya.glassgui.client.GuiPattern;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import jp.mya.glassgui.mixin.accessor.AbstractContainerScreenAccessor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.HashMap;
import java.util.Map;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import jp.mya.glassgui.client.LiquidGlassUniforms;
import jp.mya.glassgui.client.api.ReGlassApi;
import jp.mya.glassgui.client.api.ReGlassConfig;
import jp.mya.glassgui.client.api.WidgetStyle;

@Mixin(GuiGraphicsExtractor.class)
public abstract class DrawContextMixin {

    @Unique
    private static final Identifier BUTTON_TEXTURE = Identifier.withDefaultNamespace("widget/button");
    @Unique
    private static final Identifier BUTTON_DISABLED_TEXTURE = Identifier.withDefaultNamespace("widget/button_disabled");
    @Unique
    private static final Identifier BUTTON_HIGHLIGHTED_TEXTURE = Identifier.withDefaultNamespace("widget/button_highlighted");
    @Unique
    private static final Identifier VILLAGER_TRADE_ARROW_OUT_OF_STOCK = Identifier.withDefaultNamespace("container/villager/trade_arrow_out_of_stock");
    @Unique
    private static final Map<Long, Double> REGLASS$SCROLLER_Y = new HashMap<>();

    @Inject(method = "blurBeforeThisStratum", at = @At("HEAD"))
    private void mya_glass_gui$onBlurBeforeThisStratum(CallbackInfo ci) {
        LiquidGlassUniforms.get().setScreenWantsBlur(true);
    }

    // Whichever code pins the glass pass (our hook, or the vanilla blurred background of e.g. the pause menu),
    // the HUD hotbar items are drawn right after it, so they sit above the hotbar glass.
    @Inject(method = "blurBeforeThisStratum", at = @At("TAIL"))
    private void mya_glass_gui$afterBlurBeforeThisStratum(CallbackInfo ci) {
        var pending = LiquidGlassUniforms.get().pendingHudItems;
        if (pending != null) {
            LiquidGlassUniforms.get().pendingHudItems = null;
            pending.accept((net.minecraft.client.gui.GuiGraphicsExtractor) (Object) this);
        }
    }

    @Inject(method = "blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIII)V",
            at = @At("HEAD"), cancellable = true)
    private void onDrawTexture(RenderPipeline pipeline, Identifier sprite, int x, int y, int width, int height, int color, CallbackInfo ci) {
        if (mya_glass_gui$handleContainerSprite(sprite, x, y, width, height)) {
            ci.cancel();
            return;
        }

        boolean isButtonTexture = sprite.getPath().equals(BUTTON_TEXTURE.getPath())
                || sprite.getPath().equals(BUTTON_DISABLED_TEXTURE.getPath())
                || sprite.getPath().equals(BUTTON_HIGHLIGHTED_TEXTURE.getPath());

        if (isButtonTexture && (ReGlassConfig.INSTANCE.features.enableRedesign && ReGlassConfig.INSTANCE.features.buttons)) {
            boolean isHighlighted = sprite.getPath().equals(BUTTON_HIGHLIGHTED_TEXTURE.getPath());
            boolean isDisabled = sprite.getPath().equals(BUTTON_DISABLED_TEXTURE.getPath());
            boolean isTradeRowButton = ReGlassConfig.INSTANCE.features.containers && width >= 80 && width <= 100 && height == 20;
            int glassY = isTradeRowButton ? y + 1 : y;
            int glassHeight = isTradeRowButton ? height - 2 : height;
            ReGlassApi.create((GuiGraphicsExtractor)(Object) this)
                    .position(x, glassY)
                    .size(width, glassHeight)
                    .hover(isHighlighted ? 1f : 0f)
                    .style(WidgetStyle.create().tint(isDisabled ? 0xFF000000 : 0xFFFFFFFF, isDisabled ? 0.4f : 0f))
                    .render();
            ci.cancel();
        }
    }

    @Inject(method = "blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V",
            at = @At("HEAD"), cancellable = true)
    private void mya_glass_gui$onDrawSprite(RenderPipeline pipeline, Identifier sprite, int x, int y, int width, int height, CallbackInfo ci) {
        if (mya_glass_gui$handleContainerSprite(sprite, x, y, width, height)) {
            ci.cancel();
        }
    }

    @Inject(method = "blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIIIIII)V",
            at = @At("HEAD"), cancellable = true)
    private void mya_glass_gui$onDrawSlicedSprite(RenderPipeline pipeline, Identifier sprite, int spriteWidth, int spriteHeight, int u, int v, int x, int y, int width, int height, CallbackInfo ci) {
        ReGlassConfig cfg = ReGlassConfig.INSTANCE;
        if (cfg.features.enableRedesign && cfg.features.containers
                && mya_glass_gui$handleCookingProgress(sprite, spriteWidth, spriteHeight, u, v, x, y, width, height)) {
            ci.cancel();
            return;
        }
        if (cfg.features.enableRedesign && cfg.features.containers && mya_glass_gui$handleSlicedContainerSprite(sprite, x, y, width, height)) {
            ci.cancel();
        }
    }

    // Vanilla 26.2's flame/arrow sprites are opaque (they carry the GUI-gray plate). These maps drop the gray and
    // keep the shapes/colors: . skip, W white, d shade, o orange, y yellow, r red, w white(flame).
    @Unique
    private static final String[] MYA_ARROW = {
            "...............W........",
            "...............WW.......",
            "...............WWW......",
            "...............WWWW.....",
            "...............WWWWW....",
            "...............WWWWWW...",
            ".WWWWWWWWWWWWWWWWWWWWW..",
            ".WWWWWWWWWWWWWWWWWWWWWW.",
            ".WWWWWWWWWWWWWWWWWWWWWd.",
            ".ddddddddddddddWWWWWWd..",
            "...............WWWWWd...",
            "...............WWWWd....",
            "...............WWWd.....",
            "...............WWd......",
            "...............Wd.......",
            "...............d........"
    };
    @Unique
    private static final String[] MYA_FLAME = {
            ".r.........r..",
            ".or...r...rod.",
            "..o...o...o.d.",
            ".ryd..yr..yr..",
            ".oyd...o..yo..",
            ".ywd..rod.wyd.",
            "ryod..yod.oyr.",
            "owrd.rwyd.ryod",
            "ywd..oyrd..wyd",
            "wwo..owdd.owyd",
            "rwyd.ywd..ywrd",
            ".wwd.ywy..wwd.",
            "owod.owwd.owo.",
            ".ddd..ddd..ddd"
    };

    @Unique
    private static int mya_glass_gui$cookingColor(char c, boolean lit) {
        int a = lit ? 0xA6000000 : 0x55000000;
        return switch (c) {
            // 'W' = arrow (iOS progress bar in Pattern 3: grey track, blue fill), 'w' = flame core.
            case 'W' -> GuiPattern.accent() ? (lit ? 0xFF007AFF : 0x3D787880) : (lit ? 0xA6000000 : 0x55000000) | 0xFFFFFF;
            case 'w' -> (lit ? 0xA6000000 : 0x55000000) | 0xFFFFFF;
            case 'd' -> lit ? 0x70000000 : 0x38000000;
            case 'o' -> a | 0xFFB600;
            case 'y' -> a | 0xFFFF1F;
            case 'r' -> a | 0xD84C45;
            default -> 0;
        };
    }

    @Unique
    private static void mya_glass_gui$drawPattern(GuiGraphicsExtractor g, String[] map, int originX, int originY,
                                                  int fromX, int fromY, int toX, int toY, boolean lit) {
        for (int py = Math.max(0, fromY); py < Math.min(map.length, toY); py++) {
            String row = map[py];
            int px = Math.max(0, fromX);
            int end = Math.min(row.length(), toX);
            while (px < end) {
                int color = mya_glass_gui$cookingColor(row.charAt(px), lit);
                if (color == 0) {
                    px++;
                    continue;
                }
                char ch = row.charAt(px);
                int run = px + 1;
                while (run < end && row.charAt(run) == ch) {
                    run++;
                }
                g.fill(originX + px, originY + py, originX + run, originY + py + 1, color);
                px = run;
            }
        }
    }

    /** Furnace / blast furnace / smoker flame + arrow: same shapes as vanilla, minus the opaque gray plate. */
    @Unique
    private boolean mya_glass_gui$handleCookingProgress(Identifier sprite, int spriteWidth, int spriteHeight, int u, int v,
                                                        int x, int y, int width, int height) {
        String path = sprite.getPath();
        boolean arrow = path.endsWith("/burn_progress");
        boolean flame = path.endsWith("/lit_progress");
        if (!arrow && !flame) {
            return false;
        }
        if (!(path.startsWith("container/furnace/") || path.startsWith("container/blast_furnace/") || path.startsWith("container/smoker/"))) {
            return false;
        }
        String[] map = arrow ? MYA_ARROW : MYA_FLAME;
        if (map[0].length() != spriteWidth || map.length != spriteHeight) {
            return false;
        }
        GuiGraphicsExtractor g = (GuiGraphicsExtractor)(Object) this;
        int originX = x - u;
        int originY = y - v;
        // faint "empty" shape for the whole sprite, then the lit part on top
        mya_glass_gui$drawPattern(g, map, originX, originY, 0, 0, spriteWidth, spriteHeight, false);
        mya_glass_gui$drawPattern(g, map, originX, originY, u, v, u + width, v + height, true);
        return true;
    }

    @Inject(method = "blit(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIIII)V",
            at = @At("HEAD"), cancellable = true)
    private void mya_glass_gui$onBlitTexture(RenderPipeline pipeline, Identifier texture, int x, int y, float u, float v, int width, int height, int sourceWidth, int sourceHeight, int textureWidth, CallbackInfo ci) {
        if (mya_glass_gui$shouldSkipContainerTexture(texture, x, y, width, height)) {
            ci.cancel();
        }
    }

    @Inject(method = "blit(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIII)V",
            at = @At("HEAD"), cancellable = true)
    private void mya_glass_gui$onBlitTextureNoSourceSize(RenderPipeline pipeline, Identifier texture, int x, int y, float u, float v, int width, int height, int textureWidth, int textureHeight, CallbackInfo ci) {
        if (mya_glass_gui$handleModMenuButtonTexture(texture, x, y, u, v, width, height, textureWidth, textureHeight)) {
            ci.cancel();
            return;
        }
        if (mya_glass_gui$shouldSkipContainerTexture(texture, x, y, width, height)) {
            ci.cancel();
        }
    }

    @Inject(method = "blit(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIIIII)V",
            at = @At("HEAD"), cancellable = true)
    private void mya_glass_gui$onBlitTextureFull(RenderPipeline pipeline, Identifier texture, int x, int y, float u, float v, int width, int height, int sourceWidth, int sourceHeight, int textureWidth, int textureHeight, CallbackInfo ci) {
        if (mya_glass_gui$handleModMenuButtonTexture(texture, x, y, u, v, width, height, textureWidth, textureHeight)) {
            ci.cancel();
            return;
        }
        if (mya_glass_gui$shouldSkipContainerTexture(texture, x, y, width, height)) {
            ci.cancel();
        }
    }

    @Inject(method = "blit(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIIIIII)V",
            at = @At("HEAD"), cancellable = true)
    private void mya_glass_gui$onBlitTextureFullWithColor(RenderPipeline pipeline, Identifier texture, int x, int y, float u, float v, int width, int height, int sourceWidth, int sourceHeight, int textureWidth, int textureHeight, int color, CallbackInfo ci) {
        if (mya_glass_gui$handleModMenuButtonTexture(texture, x, y, u, v, width, height, textureWidth, textureHeight)) {
            ci.cancel();
            return;
        }
        if (mya_glass_gui$shouldSkipContainerTexture(texture, x, y, width, height)) {
            ci.cancel();
        }
    }

    @Unique
    private boolean mya_glass_gui$handleModMenuButtonTexture(Identifier texture, int x, int y, float u, float v, int width, int height, int textureWidth, int textureHeight) {
        ReGlassConfig cfg = ReGlassConfig.INSTANCE;
        if (!cfg.features.enableRedesign || !cfg.features.buttons) {
            return false;
        }
        if (!texture.getNamespace().equals("modmenu")) {
            return false;
        }

        String path = texture.getPath();
        if (!path.startsWith("textures/gui/") || !path.substring("textures/gui/".length()).contains("button")) {
            return false;
        }

        String fileName = path.substring("textures/gui/".length());
        Identifier iconTexture = Identifier.fromNamespaceAndPath("mya_glass_gui", "textures/gui/modmenu/" + fileName);
        boolean hovered = v > 0f && v < 40f;
        boolean disabled = v >= 40f;

        ReGlassApi.create((GuiGraphicsExtractor)(Object) this)
                .dimensions(x, y, width, height)
                .cornerRadius(Math.min(6f, Math.min(width, height) * 0.5f))
                .hover(hovered ? 1f : 0f)
                .style(WidgetStyle.create()
                        .tint(disabled ? 0x000000 : 0xFFFFFFFF, disabled ? 0.36f : 0f)
                        .layer(3))
                .screenSpace()
                .render();

        ((GuiGraphicsExtractor)(Object) this).blit(
                RenderPipelines.GUI_TEXTURED,
                iconTexture,
                x,
                y,
                u,
                v,
                width,
                height,
                textureWidth,
                textureHeight);
        return true;
    }

    @Unique
    private boolean mya_glass_gui$shouldSkipContainerTexture(Identifier texture, int x, int y, int width, int height) {
        if (!ReGlassConfig.INSTANCE.features.enableRedesign || !ReGlassConfig.INSTANCE.features.containers) {
            return false;
        }
        if (width < 100 || height < 54) {
            return false;
        }

        String path = texture.getPath();
        if (path.contains("textures/gui/container/")
                || path.contains("textures/gui/recipe_book")
                || path.contains("textures/gui/sprites/container/")
                || path.contains("container/")
                || path.contains("recipe_book")) {
            return true;
        }

        // Other mods' container screens: their background texture is drawn at the screen's top-left corner.
        if (path.startsWith("textures/gui/")
                && Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> screen) {
            AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) screen;
            return x == acc.mya_glass_gui$leftPos() && y == acc.mya_glass_gui$topPos();
        }
        return false;
    }

    @Inject(method = "fill(IIIII)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void mya_glass_gui$onFill(int x0, int y0, int x1, int y1, int color, CallbackInfo ci) {
        if (mya_glass_gui$replaceSlotHighlight(x0, y0, x1, y1, color)) {
            ci.cancel();
        }
        // Recipe-book ghost slots: vanilla's red square becomes a rounded red well wash (overlaps merge, never darken).
        if (color == 0x30FF0000 && ReGlassConfig.INSTANCE.features.enableRedesign && ReGlassConfig.INSTANCE.features.containers
                && Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?>) {
            jp.mya.glassgui.client.RedWash.add((GuiGraphicsExtractor)(Object) this, x0, y0, x1, y1);
            ci.cancel();
        }
        if (color == 0x30FFFFFF && x1 - x0 == 16 && y1 - y0 == 16 && ReGlassConfig.INSTANCE.features.enableRedesign
                && ReGlassConfig.INSTANCE.features.containers && Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?>) {
            ci.cancel();
        }
    }

    // Vanilla lays a white 16x16 veil over every recipe-book ghost item; with the red well wash it only looks like a stray square.
    @Inject(method = "fill(Lcom/mojang/blaze3d/pipeline/RenderPipeline;IIIII)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void mya_glass_gui$onFillPipeline(RenderPipeline pipeline, int x0, int y0, int x1, int y1, int color, CallbackInfo ci) {
        if (ReGlassConfig.INSTANCE.features.enableRedesign && ReGlassConfig.INSTANCE.features.containers
                && pipeline != null && String.valueOf(pipeline.getLocation()).contains("ghost")
                && Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?>) {
            ci.cancel();
        }
    }

    @Inject(method = "fillGradient(IIIIII)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void mya_glass_gui$onFillGradient(int x0, int y0, int x1, int y1, int from, int to, CallbackInfo ci) {
        if (from == to && mya_glass_gui$replaceSlotHighlight(x0, y0, x1, y1, from)) {
            ci.cancel();
        }
    }

    /** Vanilla's white 16x16 slot hover square becomes a soft glass glow. */
    @Unique
    private boolean mya_glass_gui$replaceSlotHighlight(int x0, int y0, int x1, int y1, int color) {
        ReGlassConfig cfg = ReGlassConfig.INSTANCE;
        if (!cfg.features.enableRedesign || !cfg.features.containers) {
            return false;
        }
        if (color != 0x80FFFFFF || x1 - x0 != 16 || y1 - y0 != 16) {
            return false;
        }
        if (!(Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?>)) {
            return false;
        }
        mya_glass_gui$renderSlotGlow(x0 + 8, y0 + 8);
        return true;
    }

    /** Slot coordinates are container-local; glass elements are drawn in screen space. */
    @Unique
    private void mya_glass_gui$renderSlotGlow(int localCenterX, int localCenterY) {
        int offX = 0;
        int offY = 0;
        if (Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> screen) {
            AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) screen;
            offX = acc.mya_glass_gui$leftPos();
            offY = acc.mya_glass_gui$topPos();
        }
        // Vanilla also paints this square on every slot a drag passes over; only the slot under the cursor gets the lens.
        Minecraft mc = Minecraft.getInstance();
        double[] cx = new double[1];
        double[] cy = new double[1];
        org.lwjgl.glfw.GLFW.glfwGetCursorPos(mc.getWindow().handle(), cx, cy);
        double gx = cx[0] * mc.getWindow().getGuiScaledWidth() / Math.max(1, mc.getWindow().getScreenWidth());
        double gy = cy[0] * mc.getWindow().getGuiScaledHeight() / Math.max(1, mc.getWindow().getScreenHeight());
        if (Math.abs(gx - (offX + localCenterX)) > 9 || Math.abs(gy - (offY + localCenterY)) > 9) {
            return;
        }
        ReGlassApi.create((GuiGraphicsExtractor)(Object) this)
                // Same look as the hotbar selector: 22x22 circle, focus illumination, own layer (above slot plates).
                .dimensions(offX + localCenterX - 11, offY + localCenterY - 11, 22, 22)
                .cornerRadius(6f)
                .style(WidgetStyle.lens().layer(3))
                .screenSpace()
                .render();
    }

    /** Recipe cells get the same lens highlight as inventory slots when the mouse is over them. */
    @Unique
    private void mya_glass_gui$renderRecipeCellHover(int x, int y, int w, int h) {
        Minecraft mc = Minecraft.getInstance();
        double[] mx = new double[1];
        double[] my = new double[1];
        org.lwjgl.glfw.GLFW.glfwGetCursorPos(mc.getWindow().handle(), mx, my);
        double gx = mx[0] * mc.getWindow().getGuiScaledWidth() / Math.max(1, mc.getWindow().getScreenWidth());
        double gy = my[0] * mc.getWindow().getGuiScaledHeight() / Math.max(1, mc.getWindow().getScreenHeight());
        if (gx < x || gx >= x + w || gy < y || gy >= y + h) {
            return;
        }
        ReGlassApi.create((GuiGraphicsExtractor)(Object) this)
                .dimensions(x + w / 2 - 11, y + h / 2 - 11, 22, 22)
                .cornerRadius(6f)
                .style(WidgetStyle.lens().layer(3))
                .screenSpace()
                .render();
    }

    @Unique
    private boolean mya_glass_gui$handleContainerSprite(Identifier sprite, int x, int y, int width, int height) {
        ReGlassConfig cfg = ReGlassConfig.INSTANCE;
        if (!cfg.features.enableRedesign || !cfg.features.containers) {
            return false;
        }

        String path = sprite.getPath();
        if (path.equals("container/slot_highlight_back") || path.equals("container/slot_highlight_front")) {
            // Vanilla's square slot hover becomes one soft glass glow (drawn once, on the "back" layer).
            if (path.endsWith("back")) {
                mya_glass_gui$renderSlotGlow(x + width / 2, y + height / 2);
            }
            return true;
        }
        if (path.equals("recipe_book/button") || path.equals("recipe_book/button_highlighted")) {
            mya_glass_gui$renderRoundSprite(x, y, width, height, path.contains("highlighted") ? 1f : 0f, 3);
            ((GuiGraphicsExtractor)(Object) this).fakeItem(new ItemStack(Items.KNOWLEDGE_BOOK), x + width / 2 - 8, y + height / 2 - 8);
            return true;
        }

        if (path.equals("container/villager/out_of_stock")) {
            mya_glass_gui$renderTradeArrowOutOfStock(x, y, width, height);
            return true;
        }
        if (path.startsWith("container/") && path.endsWith("/error") && !path.startsWith("container/beacon")) {
            // No error cross: the arrow stays as drawn by ProgressMarks.
            return true;
        }

        if (path.startsWith("container/loom/pattern") || path.startsWith("container/stonecutter/recipe")) {
            // Pattern / recipe cells are drawn by the screen's own plate; no per-cell highlight.
            return true;
        }
        if (path.startsWith("container/enchanting_table/enchantment_slot")) {
            return true;
        }

        if (mya_glass_gui$isScroller(path)) {
            mya_glass_gui$renderScroller(x, y, width, height, path.contains("disabled"));
            return true;
        }

        if (path.startsWith("container/beacon/button")) {
            return true;
        }

        if (path.equals("container/slot")
                || path.equals("container/horse/chest_slots")
                || path.equals("container/slot/banner")
                || path.equals("container/slot/dye")
                || path.equals("container/slot/banner_pattern")
                || path.equals("container/slot/lapis_lazuli")
                || path.equals("container/slot/brewing_fuel")
                || path.equals("container/slot/potion")) {
            return true;
        }

        if (path.equals("widget/text_field")
                || path.equals("widget/text_field_highlighted")
                || path.equals("container/anvil/text_field")
                || path.equals("container/anvil/text_field_disabled")) {
            if (path.startsWith("container/anvil/text_field")) {
                mya_glass_gui$renderTextField(x - 56, y, 170, height, path.contains("highlighted"));
            } else {
                mya_glass_gui$renderTextField(x, y, width, height, path.contains("highlighted"));
            }
            return true;
        }

        if (path.equals("recipe_book/tab") || path.equals("recipe_book/tab_selected")) {
            mya_glass_gui$renderRoundSprite(x, y, width, height, path.contains("selected") ? 1f : 0f, 3);
            return true;
        }

        if (path.startsWith("recipe_book/filter") || path.startsWith("recipe_book/furnace_filter")) {
            mya_glass_gui$renderRecipeFilterBackground(x, y, width, height, path.contains("enabled") || path.contains("highlighted") ? 1f : 0f);
            mya_glass_gui$renderRecipeFilterIcon(path, x, y, width, height);
            return true;
        }

        if (path.startsWith("recipe_book/slot_")) {
            mya_glass_gui$renderRecipeCellHover(x, y, width, height);
            // Drawn as one recessed plate under the whole grid (RecipeBookComponentMixin).
            return true;
        }

        if (path.startsWith("container/creative_inventory/tab_")) {
            boolean selected = path.contains("_selected_");
            int size = Math.min(24, Math.min(width, height));
            int cx = x + width / 2;
            int cy = y + height / 2;
            ReGlassApi.create((GuiGraphicsExtractor)(Object) this)
                    .dimensions(cx - size / 2, cy - size / 2, size, size)
                    .cornerRadius(size * 0.5f)
                    .hover(selected ? 1f : 0f)
                    .style(GuiPattern.tab(selected, WidgetStyle.create()
                            .tint(0x000000, selected ? 0.22f : 0.12f)
                            .layer(selected ? 3 : 2)))
                    .screenSpace()
                    .render();
            return true;
        }

        return false;
    }

    @Unique
    private boolean mya_glass_gui$handleSlicedContainerSprite(Identifier sprite, int x, int y, int width, int height) {
        String path = sprite.getPath();
        if (path.equals("container/horse/chest_slots")
                || path.equals("container/brewing_stand/fuel_length")
                || path.equals("container/brewing_stand/brew_progress")
                || path.equals("container/brewing_stand/bubbles")) {
            return true;
        }

        if (mya_glass_gui$isScroller(path)) {
            mya_glass_gui$renderScroller(x, y, width, height, path.contains("disabled"));
            return true;
        }

        return false;
    }

    @Unique
    private boolean mya_glass_gui$isScroller(String path) {
        return path.equals("container/villager/scroller")
                || path.equals("container/villager/scroller_disabled")
                || path.equals("container/creative_inventory/scroller")
                || path.equals("container/creative_inventory/scroller_disabled")
                || path.equals("container/loom/scroller")
                || path.equals("container/loom/scroller_disabled")
                || path.equals("container/stonecutter/scroller")
                || path.equals("container/stonecutter/scroller_disabled");
    }

    @Unique
    private void mya_glass_gui$renderScroller(int x, int y, int width, int height, boolean disabled) {
        if (disabled) {
            return;
        }
        long scrollerKey = mya_glass_gui$scrollerKey(x, width, height);
        double renderY = mya_glass_gui$getInterpolatedScrollerY(scrollerKey, y);
        int thumbWidth = Math.max(5, Math.min(width, 8));
        int thumbHeight = Math.max(12, height);
        int cx = x + width / 2;
        ReGlassApi.create((GuiGraphicsExtractor)(Object) this)
                .dimensions(cx - thumbWidth / 2, (int)Math.round(renderY), thumbWidth, thumbHeight)
                .cornerRadius(thumbWidth * 0.5f)
                .hover(0.7f)
                .style(WidgetStyle.create()
                        .tint(0x000000, 0.18f)
                        .fadeKey(scrollerKey)
                        .layer(4))
                .screenSpace()
                .render();
    }

    @Unique
    private double mya_glass_gui$getInterpolatedScrollerY(long key, int y) {
        Double current = REGLASS$SCROLLER_Y.get(key);
        if (current == null || Math.abs(current - y) > 80.0) {
            current = (double)y;
        } else {
            double dt = LiquidGlassUniforms.get().getFrameDeltaSeconds();
            double alpha = 1.0 - Math.exp(-Math.max(0.0, dt) / 0.08);
            if (alpha < 0.0) alpha = 0.0;
            if (alpha > 1.0) alpha = 1.0;
            current += (y - current) * alpha;
            if (Math.abs(current - y) < 0.01) {
                current = (double)y;
            }
        }
        if (REGLASS$SCROLLER_Y.size() > 64) {
            REGLASS$SCROLLER_Y.clear();
        }
        REGLASS$SCROLLER_Y.put(key, current);
        return current;
    }

    @Unique
    private long mya_glass_gui$scrollerKey(int x, int width, int height) {
        long h = 1469598103934665603L;
        h ^= x;
        h *= 1099511628211L;
        h ^= width;
        h *= 1099511628211L;
        h ^= height;
        h *= 1099511628211L;
        return h;
    }

    @Unique
    private void mya_glass_gui$renderTradeArrowOutOfStock(int x, int y, int width, int height) {
        int arrowWidth = 20;
        int arrowHeight = 18;
        ((GuiGraphicsExtractor)(Object) this).blitSprite(
                RenderPipelines.GUI_TEXTURED,
                VILLAGER_TRADE_ARROW_OUT_OF_STOCK,
                x + (width - arrowWidth) / 2,
                y + (height - arrowHeight) / 2,
                arrowWidth,
                arrowHeight);
    }

    @Unique
    private void mya_glass_gui$renderTextField(int x, int y, int width, int height, boolean highlighted) {
        ReGlassApi.create((GuiGraphicsExtractor)(Object) this)
                .dimensions(x, y, width, height)
                .cornerRadius(6)
                .hover(GuiPattern.plates() && highlighted ? 1f : 0f)
                .style(GuiPattern.field(WidgetStyle.create().tint(0x000000, 0.16f).layer(3)))
                .screenSpace()
                .render();
    }

    @Unique
    private void mya_glass_gui$renderRecipeFilterIcon(String path, int x, int y, int width, int height) {
        String file = path.substring("recipe_book/".length());
        Identifier texture = Identifier.fromNamespaceAndPath("mya_glass_gui", "textures/gui/recipe_book/filter_icons/" + file + ".png");
        ((GuiGraphicsExtractor)(Object) this).blit(
                RenderPipelines.GUI_TEXTURED,
                texture,
                x,
                y,
                0.0f,
                0.0f,
                width,
                height,
                26,
                16,
                26,
                16);
    }

    @Unique
    private void mya_glass_gui$renderRecipeFilterBackground(int x, int y, int width, int height, float hover) {
        ReGlassApi.create((GuiGraphicsExtractor)(Object) this)
                .dimensions(x, y, width, height)
                .cornerRadius(6)
                .hover(hover)
                .style(WidgetStyle.create()
                        .tint(0x000000, hover > 0f ? 0.20f : 0.12f)
                        .layer(3))
                .screenSpace()
                .render();
    }

    @Unique
    private void mya_glass_gui$renderRoundSprite(int x, int y, int width, int height, float hover, int layer) {
        int size = Math.min(width, height);
        if (size > 18) {
            size -= 2;
        }
        int cx = x + width / 2;
        int cy = y + height / 2;
        ReGlassApi.create((GuiGraphicsExtractor)(Object) this)
                .dimensions(cx - size / 2, cy - size / 2, size, size)
                .cornerRadius(size * 0.5f)
                .hover(hover)
                .style(WidgetStyle.create()
                        .tint(0x000000, hover > 0f ? 0.20f : 0.12f)
                        .layer(layer))
                .screenSpace()
                .render();
    }
}

