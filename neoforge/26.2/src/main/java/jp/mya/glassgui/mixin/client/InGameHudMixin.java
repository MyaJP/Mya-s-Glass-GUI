package jp.mya.glassgui.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import jp.mya.glassgui.client.LiquidGlassUniforms;
import jp.mya.glassgui.client.api.ReGlassApi;
import jp.mya.glassgui.client.api.ReGlassConfig;
import jp.mya.glassgui.client.api.WidgetStyle;
import jp.mya.glassgui.client.lens.HeldDecorations;
import jp.mya.glassgui.client.lens.LensStrata;
import jp.mya.glassgui.client.lens.SlotLens;
import jp.mya.glassgui.client.lens.SlotLensPass;
import jp.mya.glassgui.mixin.accessor.DrawContextAccessor;

@Mixin(Hud.class)
public abstract class InGameHudMixin {

    @Shadow @Final private Minecraft minecraft;

    @Shadow
    protected abstract void extractSlot(
            GuiGraphicsExtractor context,
            int x,
            int y,
            DeltaTracker tickCounter,
            Player player,
            ItemStack stack,
            int seed
    );

    @Unique private double mya_glass_gui$slotBlobX = Double.NaN;
    @Unique private int mya_glass_gui$lastSelected = -1;

    @Inject(method = "extractItemHotbar", at = @At("HEAD"), cancellable = true)
    private void mya_glass_gui$onRenderHotbar(
            GuiGraphicsExtractor context, DeltaTracker tickCounter, CallbackInfo ci
    ) {
        if (!ReGlassConfig.INSTANCE.features.enableRedesign
                || !ReGlassConfig.INSTANCE.features.hotbar) {
            return;
        }
        if (this.minecraft.gameMode != null && this.minecraft.gameMode.isSpectator()) {
            return;
        }

        Player player = this.getCameraPlayer();
        if (player == null) {
            return;
        }

        if (this.minecraft.gui.hud.isHidden()) {
            return;
        }

        // A container GUI has its own hotbar; hide the HUD one so the two never overlap. The settings screen covers
        // the place of the hotbar with its panels.
        if (this.minecraft.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>
                || this.minecraft.gui.screen() instanceof jp.mya.glassgui.client.settings.SidebarSettingsScreen) {
            ci.cancel();
            return;
        }

        // A menu (options, pause, ...) has glass of its own. The glass pass is pinned at the first glass widget,
        // and everything the HUD draws afterwards (items, health, hunger, XP...) would land in front of it.
        // So while a menu is open, queue the hotbar glass but let the menu pin the pass: the whole HUD ends up behind.
        Screen openScreen = this.minecraft.gui.screen();
        boolean menuOpen = openScreen != null && !(openScreen instanceof net.minecraft.client.gui.screens.ChatScreen);
        List<int[]> blockers = List.of();
        // While a menu is open the HUD glass is queued without pinning the pass; the menu pins it after the whole HUD,
        // which puts hotbar, items and status bars behind the menu's glass.
        LiquidGlassUniforms.get().deferPin = menuOpen;
        if (menuOpen) {
            LiquidGlassUniforms.get().hudDeferred = true;
        }

        ci.cancel();

        int hotbarWidth = 182;
        int hotbarHeight = 22;
        int x = this.minecraft.getWindow().getGuiScaledWidth() / 2 - hotbarWidth / 2;
        int offhandY = this.minecraft.getWindow().getGuiScaledHeight() - hotbarHeight;

        // Under a menu the items sit below the plate's glass, so keep the plate's blur minimal to keep them crisp.
        // Under a menu the items sit below the plate's glass: keep it glass (veil, rim, shadow) but without
        // blur and edge refraction, so the items underneath stay undistorted.
        // The plates are drawn inside the 22 px hotbar so that the selection lens is taller than the bar, as on iOS:
        // the bar's edge then shows through the lens. Its ends are half circles, as on the iOS tab bar, so it runs a
        // little past the vanilla width to keep the end items and their counts inside.
        int inset = 2;
        int reach = 4;
        int plateHeight = hotbarHeight - 2 * inset;
        ReGlassApi.create(context)
                .dimensions(x + inset - reach, offhandY + inset, hotbarWidth - 2 * inset + 2 * reach, plateHeight)
                .cornerRadius(plateHeight * 0.5f)
                .style(mya_glass_gui$plateStyle(false))
                .render();

        int selectedSlot = player.getInventory().getSelectedSlot();

        // Eased relative to the hotbar, so that resizing the window moves the selection with the bar at once.
        int targetOffset = selectedSlot * 20;
        if (Double.isNaN(this.mya_glass_gui$slotBlobX)) {
            this.mya_glass_gui$slotBlobX = targetOffset;
        }

        double deltaTicks = tickCounter.getRealtimeDeltaTicks();
        double deltaSeconds = deltaTicks / 20.0;

        double tau = 0.08;
        double alpha = 1.0 - Math.exp(-deltaSeconds / tau);
        if (alpha < 0.0) alpha = 0.0;
        if (alpha > 1.0) alpha = 1.0;

        this.mya_glass_gui$slotBlobX += (targetOffset - this.mya_glass_gui$slotBlobX) * alpha;

        int circleX = x + (int) Math.round(this.mya_glass_gui$slotBlobX);

        // Behind a menu the selection stays a piece of glass; otherwise it is the slot lens, drawn over the items below.
        if (menuOpen) {
            ReGlassApi.create(context)
                    .dimensions(circleX, offhandY, hotbarHeight, hotbarHeight)
                    .cornerRadius(6f)
                    .style(mya_glass_gui$selectorStyle(false))
                    .render();
        }

        ItemStack offHandStack = player.getOffhandItem();
        int offhandX = 0;
        boolean hasOffhand = !offHandStack.isEmpty();
        if (hasOffhand) {
            HumanoidArm arm = player.getMainArm().getOpposite();
            offhandX = (arm == HumanoidArm.LEFT ? x - hotbarHeight - 4 : x + hotbarWidth + 4);

            ReGlassApi.create(context)
                    .dimensions(offhandX + inset, offhandY + inset, plateHeight, plateHeight)
                    .cornerRadius(plateHeight * 0.5f)
                    .style(mya_glass_gui$plateStyle(false))
                    .render();
        }

        final int fx = x, fy = offhandY, fOffX = offhandX;
        final boolean fHasOffhand = hasOffhand;
        final ItemStack fOffStack = offHandStack;
        final Screen fScreen = openScreen;
        java.util.function.Consumer<GuiGraphicsExtractor> drawItems = g -> {
            List<int[]> bl = (menuOpen && fScreen != null) ? mya_glass_gui$collectBlockers(fScreen) : List.of();
            for (int i = 0; i < 9; ++i) {
                mya_glass_gui$extractSlotClipped(g, fx + 3 + i * 20, fy + 3, tickCounter, player, player.getInventory().getItem(i), i + 1, bl);
            }
            if (fHasOffhand) {
                mya_glass_gui$extractSlotClipped(g, fOffX + 3, fy + 3, tickCounter, player, fOffStack, 0, bl);
            }
        };
        if (menuOpen) {
            // Items go above the glass, drawn once the menu has pinned the glass pass (clipped around menu widgets).
            LiquidGlassUniforms.get().pendingHudItems = drawItems;
            LiquidGlassUniforms.get().tryApplyBlur(context);
        } else {
            // The glass pass first (plate under the items), then the items, then the lens over them.
            LiquidGlassUniforms.get().tryApplyBlur(context);
            mya_glass_gui$drawUnderLens(context, drawItems, x + 11 + selectedSlot * 20, offhandY + 11, (float) deltaSeconds);
        }
        LiquidGlassUniforms.get().deferPin = false;
    }

    /** Draws the hotbar items with the slot lens on the selected slot, gliding there as the selection changes. */
    @Unique
    private void mya_glass_gui$drawUnderLens(GuiGraphicsExtractor context,
                                             java.util.function.Consumer<GuiGraphicsExtractor> drawItems,
                                             int centerX, int centerY, float deltaSeconds) {
        SlotLens lens = SlotLens.hotbar();
        lens.target(centerX, centerY);
        if (!lens.update(this, deltaSeconds, false)) {
            drawItems.accept(context);
            return;
        }
        LensStrata strata = (LensStrata) ((DrawContextAccessor) context).getGuiRenderState();
        strata.mya_glass_gui$backdropBeforeNextStratum();
        HeldDecorations.start();
        List<java.util.function.Consumer<GuiGraphicsExtractor>> decorations;
        try {
            drawItems.accept(context);
        } finally {
            decorations = HeldDecorations.take();
        }
        SlotLensPass.active = lens;
        strata.mya_glass_gui$lensBeforeNextStratum();
        for (var decoration : decorations) {
            decoration.accept(context);
        }
    }

    @Unique
    private static WidgetStyle mya_glass_gui$plateStyle(boolean menuOpen) {
        WidgetStyle st = new WidgetStyle().tint(0x000000, 0.3f).layer(0);
        if (menuOpen) {
            st.exactBlurRadius(1).refractionThickness(0.5f).refractionFactor(1.5f).refractionDispersion(0f);
        }
        return st;
    }

    @Unique
    private static WidgetStyle mya_glass_gui$selectorStyle(boolean menuOpen) {
        WidgetStyle st = WidgetStyle.lens().layer(1);
        if (menuOpen) {
            st.exactBlurRadius(1).refractionThickness(3f).refractionDispersion(0f);
        }
        return st;
    }

    @Unique
    private static List<int[]> mya_glass_gui$collectBlockers(Screen screen) {
        List<int[]> out = new ArrayList<>();
        for (GuiEventListener child : screen.children()) {
            if (child instanceof AbstractWidget w && w.visible && w.getWidth() > 0 && w.getHeight() > 0) {
                out.add(new int[]{w.getX(), w.getY(), w.getX() + w.getWidth(), w.getY() + w.getHeight()});
            }
        }
        return out;
    }

    /** Draws a hotbar slot, leaving out the parts that a menu widget covers. */
    @Unique
    private void mya_glass_gui$extractSlotClipped(GuiGraphicsExtractor context, int x, int y, DeltaTracker tick, Player player, ItemStack stack, int seed, List<int[]> blockers) {
        if (blockers.isEmpty()) {
            this.extractSlot(context, x, y, tick, player, stack, seed);
            return;
        }
        // Slot area including the stack-count text.
        List<int[]> parts = new ArrayList<>();
        parts.add(new int[]{x - 1, y - 1, x + 18, y + 18});
        for (int[] b : blockers) {
            List<int[]> next = new ArrayList<>();
            for (int[] r : parts) {
                int ix0 = Math.max(r[0], b[0]), iy0 = Math.max(r[1], b[1]);
                int ix1 = Math.min(r[2], b[2]), iy1 = Math.min(r[3], b[3]);
                if (ix0 >= ix1 || iy0 >= iy1) {
                    next.add(r);
                    continue;
                }
                if (r[1] < iy0) next.add(new int[]{r[0], r[1], r[2], iy0});   // above the widget
                if (iy1 < r[3]) next.add(new int[]{r[0], iy1, r[2], r[3]});   // below
                if (r[0] < ix0) next.add(new int[]{r[0], iy0, ix0, iy1});     // left
                if (ix1 < r[2]) next.add(new int[]{ix1, iy0, r[2], iy1});     // right
            }
            parts = next;
        }
        for (int[] p : parts) {
            context.enableScissor(p[0], p[1], p[2], p[3]);
            this.extractSlot(context, x, y, tick, player, stack, seed);
            context.disableScissor();
        }
    }

    @Shadow
    private Player getCameraPlayer() {
        throw new AssertionError("Mixin application failed!");
    }
}

