package jp.mya.glassgui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.Slot;
import jp.mya.glassgui.mixin.AbstractContainerScreenAccessor;

/** Minecraft の画面とつなぐ部分（バージョンごとに違う） */
public final class GlassClient {
    /** 同じフレームで大きな背景が2回に分かれて描かれても（チェストなど）、板は1回だけ描く */
    private static Screen lastScreen;
    private static long lastNs;
    private static final long SAME_FRAME_NS = 500_000L;

    private GlassClient() {}

    private static Glass.Painter painter(GuiGraphics g) {
        return (x0, y0, x1, y1, z, argb) -> g.fill(RenderType.gui(), x0, y0, x1, y1, z, argb);
    }

    /** スプライトを描き直したら true */
    public static boolean sprite(GuiGraphics g, ResourceLocation id, int x, int y, int w, int h, int z) {
        if (!"minecraft".equals(id.getNamespace())) return false;
        String path = id.getPath();
        if (Glass.sprite(painter(g), path, x, y, w, h, z)) return true;
        // 念のため: 入れ物の背景がスプライトで来た場合
        if (path.startsWith("container/") && w >= 90 && h >= 30) {
            return containerPanel(g);
        }
        return false;
    }

    /** 大きなテクスチャの描画。入れ物の背景だったら止めて、板とスロットを描く */
    public static boolean texture(GuiGraphics g, ResourceLocation id, boolean uIsZero, int w, int h) {
        if (!"minecraft".equals(id.getNamespace())) return false;
        if (!Glass.isContainerBackground(id.getPath(), uIsZero, w, h)) return false;
        return containerPanel(g);
    }

    private static boolean containerPanel(GuiGraphics g) {
        Screen screen = Minecraft.getInstance().screen;
        if (!(screen instanceof AbstractContainerScreen<?> acs)) return false;
        long now = System.nanoTime();
        boolean again = screen == lastScreen && now - lastNs < SAME_FRAME_NS;
        lastScreen = screen;
        lastNs = now;
        if (!again) {
            AbstractContainerScreenAccessor a = (AbstractContainerScreenAccessor) acs;
            int left = a.glass_gui$leftPos();
            int top = a.glass_gui$topPos();
            Glass.Painter p = painter(g);
            Glass.panel(p, left, top, a.glass_gui$imageWidth(), a.glass_gui$imageHeight(), 0);
            for (Slot slot : acs.getMenu().slots) {
                if (slot.isActive()) {
                    Glass.slot(p, left + slot.x - 1, top + slot.y - 1, 0);
                }
            }
        }
        return true;
    }

    /** 1.21.1 のツールチップ背景（x,y は文字の左上） */
    public static void tooltip(GuiGraphics g, int x, int y, int w, int h, int z) {
        Glass.tooltip(painter(g), x - 4, y - 4, w + 8, h + 8, z);
    }
}
