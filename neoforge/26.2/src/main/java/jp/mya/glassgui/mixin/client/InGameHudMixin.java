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

        // A container GUI has its own hotbar; hide the HUD one so the two never overlap.
        if (this.minecraft.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) {
            ci.cancel();
            return;
        }

        // A menu (options, pause, ...) has glass of its own. The glass pass is pinned at the first glass widget,
        // and everything the HUD draws afterwards (items, health, hunger, XP...) would land in front of it.
        // So while a menu is open, queue the hotbar glass but let the menu pin the pass: the whole HUD ends up behind.
        Screen openScreen = this.minecraft.gui.screen();
        boolean menuOpen = openScreen != null && !(openScreen instanceof net.minecraft.client.gui.screens.ChatScreen);
        List<int[]> blockers = List.of();
        // Under a menu no glass is queued by the HUD at all: the plate is flat so the items stay crisp,
        // and the menu's own glass is the first to pin the pass, which puts the whole HUD behind it.

        ci.cancel();

        int hotbarWidth = 182;
        int hotbarHeight = 22;
        int x = this.minecraft.getWindow().getGuiScaledWidth() / 2 - hotbarWidth / 2;
        int offhandY = this.minecraft.getWindow().getGuiScaledHeight() - hotbarHeight;

        // Under a menu the items sit below the plate's glass, so keep the plate's blur minimal to keep them crisp.
        if (menuOpen) {
            mya_glass_gui$flatPlate(context, x, offhandY, hotbarWidth, hotbarHeight, 0x59000000);
        } else {
            ReGlassApi.create(context)
                    .dimensions(x, offhandY, hotbarWidth, hotbarHeight)
                    .cornerRadius(6)
                    .style(new WidgetStyle().tint(0x000000, 0.3f).layer(0))
                    .render();
        }

        int selectedSlot = player.getInventory().getSelectedSlot();

        int targetCircleX = x - 1 + selectedSlot * 20;
        if (Double.isNaN(this.mya_glass_gui$slotBlobX)) {
            this.mya_glass_gui$slotBlobX = targetCircleX;
        }

        double deltaTicks = tickCounter.getRealtimeDeltaTicks();
        double deltaSeconds = deltaTicks / 20.0;

        double tau = 0.08;
        double alpha = 1.0 - Math.exp(-deltaSeconds / tau);
        if (alpha < 0.0) alpha = 0.0;
        if (alpha > 1.0) alpha = 1.0;

        this.mya_glass_gui$slotBlobX += (targetCircleX - this.mya_glass_gui$slotBlobX) * alpha;

        int circleX = (int) Math.round(this.mya_glass_gui$slotBlobX) + 1;

        if (menuOpen) {
            mya_glass_gui$flatPlate(context, circleX, offhandY, hotbarHeight, hotbarHeight, 0x40FFFFFF);
        } else {
            ReGlassApi.create(context)
                    .dimensions(circleX, offhandY, hotbarHeight, hotbarHeight)
                    .cornerRadius(6f)
                    .style(WidgetStyle.lens().layer(1))
                    .render();
        }

        for (int i = 0; i < 9; ++i) {
            int itemX = x + 3 + i * 20;
            int itemY = offhandY + 3;
            mya_glass_gui$extractSlotClipped(context, itemX, itemY, tickCounter, player, player.getInventory().getItem(i), i + 1, blockers);
        }

        ItemStack offHandStack = player.getOffhandItem();
        if (!offHandStack.isEmpty()) {
            HumanoidArm arm = player.getMainArm().getOpposite();
            int offhandX = (arm == HumanoidArm.LEFT ? x - hotbarHeight - 4 : x + hotbarWidth + 4);

            if (menuOpen) {
                mya_glass_gui$flatPlate(context, offhandX, offhandY, hotbarHeight, hotbarHeight, 0x59000000);
            } else {
                ReGlassApi.create(context)
                        .dimensions(offhandX, offhandY, hotbarHeight, hotbarHeight)
                        .cornerRadius(6f)
                        .style(new WidgetStyle().tint(0x000000, 0.3f).layer(0))
                        .render();
            }

            mya_glass_gui$extractSlotClipped(context, offhandX + 3, offhandY + 3, tickCounter, player, offHandStack, 0, blockers);
        }

        LiquidGlassUniforms.get().tryApplyBlur(context);
        LiquidGlassUniforms.get().deferPin = false;
    }

    /** Flat rounded plate (no glass), used under menus so the hotbar contents stay crisp. */
    @Unique
    private static void mya_glass_gui$flatPlate(GuiGraphicsExtractor c, int x, int y, int w, int h, int color) {
        c.fill(x + 2, y, x + w - 2, y + h, color);
        c.fill(x + 1, y + 1, x + 2, y + h - 1, color);
        c.fill(x + w - 2, y + 1, x + w - 1, y + h - 1, color);
        c.fill(x, y + 2, x + 1, y + h - 2, color);
        c.fill(x + w - 1, y + 2, x + w, y + h - 2, color);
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

