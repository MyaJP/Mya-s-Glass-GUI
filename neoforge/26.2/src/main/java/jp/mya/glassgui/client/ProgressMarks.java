package jp.mya.glassgui.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.CartographyTableMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.inventory.Slot;

/**
 * The container backgrounds are skipped (replaced by glass), and in vanilla the crafting/anvil/etc. arrows and plus
 * signs are baked into those background textures. This redraws them between the (possibly moved) slots.
 */
public final class ProgressMarks {
    private static final int FILL = 0xA6FFFFFF;

    /** Centre of the arrow drawn this frame (for the white error cross), or MIN_VALUE if none. */
    public static int arrowCx = Integer.MIN_VALUE;
    public static int arrowCy = Integer.MIN_VALUE;

    private ProgressMarks() {
    }

    private static final float CROSS_SIZE = 11f;      // gui px, overall width/height (as tall as the arrow head)
    private static final float CROSS_THICK = 1.5f;    // gui px, thickness of each bar
    private static double crossCachedScale = -1;
    private static int[][] crossAlpha;                // anti-aliased coverage per framebuffer pixel (0..255)
    private static int crossHalf;                     // grid is (2*half) x (2*half) framebuffer pixels

    /**
     * Coverage of two crossed 45-degree flat-ended bars (box SDF), from a signed distance field per framebuffer pixel
     * with a soft ~1.5 px ramp, the same way the glass shader makes its edges smooth.
     */
    private static void buildCross(double scale) {
        int half = (int) Math.ceil(CROSS_SIZE * scale / 2.0) + 1;
        int n = half * 2;
        int[][] grid = new int[n][n];
        double r = CROSS_THICK / 2.0;
        double h = CROSS_SIZE / 2.0 * Math.sqrt(2.0) - r;      // half length of a bar (flat ends), so the corners reach CROSS_SIZE
        double c = Math.sqrt(0.5);
        final double ramp = 1.5;                               // edge softness in framebuffer pixels
        for (int j = 0; j < n; j++) {
            for (int i = 0; i < n; i++) {
                double x = (i - half + 0.5) / scale;           // gui px relative to the centre, pixel centre
                double y = (j - half + 0.5) / scale;
                double best = Double.MAX_VALUE;
                for (int k = 0; k < 2; k++) {
                    double u = (k == 0) ? (x + y) * c : (x - y) * c;   // along the bar
                    double v = (k == 0) ? (-x + y) * c : (x + y) * c;  // across the bar
                    double dx = Math.abs(u) - h, dy = Math.abs(v) - r;
                    double d = Math.hypot(Math.max(dx, 0.0), Math.max(dy, 0.0)) + Math.min(Math.max(dx, dy), 0.0); // box SDF (gui px)
                    best = Math.min(best, d);
                }
                double cov = Math.max(0.0, Math.min(1.0, 0.5 - best * scale / ramp));
                grid[j][i] = (int) Math.round(0xE6 * cov);
            }
        }
        crossAlpha = grid;
        crossHalf = half;
        crossCachedScale = scale;
    }

    /**
     * Error cross: two thin white rounded bars crossed at 45 degrees, anti-aliased (drawn per framebuffer pixel with graded
     * alpha, so the edges are smooth at any GUI scale). 11 px overall, 1.5 px thick. Centred on (cx, cy).
     */
    public static void cross(GuiGraphicsExtractor g, int cx, int cy) {
        double scale = 2.0;
        try {
            scale = net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale();
        } catch (Throwable ignored) {
        }
        scale = Math.max(1.0, scale);
        if (crossAlpha == null || crossCachedScale != scale) {
            buildCross(scale);
        }
        int n = crossHalf * 2;
        g.pose().pushMatrix();
        g.pose().translate(cx, cy);
        g.pose().scale((float) (1.0 / scale), (float) (1.0 / scale));
        for (int j = 0; j < n; j++) {
            int[] row = crossAlpha[j];
            int i = 0;
            while (i < n) {
                int a = row[i];
                if (a == 0) {
                    i++;
                    continue;
                }
                int k = i + 1;
                while (k < n && row[k] == a) {
                    k++;
                }
                g.fill(i - crossHalf, j - crossHalf, k - crossHalf, j - crossHalf + 1, (a << 24) | 0xFFFFFF);
                i = k;
            }
        }
        g.pose().popMatrix();
    }

    public static void draw(GuiGraphicsExtractor g, AbstractContainerMenu menu, int leftPos, int topPos) {
        arrowCx = Integer.MIN_VALUE;
        arrowCy = Integer.MIN_VALUE;
        if (menu instanceof CraftingMenu) {
            int gridRight = 0;
            for (int i = 1; i <= 9; i++) {
                gridRight = Math.max(gridRight, menu.slots.get(i).x + 16);
            }
            arrowBetween(g, leftPos, topPos, gridRight, menu.slots.get(0));
        } else if (menu instanceof InventoryMenu) {
            int gridRight = 0;
            for (int i = 1; i <= 4; i++) {
                gridRight = Math.max(gridRight, menu.slots.get(i).x + 16);
            }
            arrowBetween(g, leftPos, topPos, gridRight, menu.slots.get(0));
        } else if (menu instanceof AnvilMenu && menu.slots.size() > 2) {
            Slot a = menu.slots.get(0);
            Slot b = menu.slots.get(1);
            plus(g, leftPos + (a.x + 16 + b.x) / 2, topPos + a.y + 8);
            arrowBetween(g, leftPos, topPos, b.x + 16, menu.slots.get(2));
        } else if (menu instanceof SmithingMenu && menu.slots.size() > 3) {
            arrowBetween(g, leftPos, topPos, menu.slots.get(2).x + 16, menu.slots.get(3));
        } else if (menu instanceof GrindstoneMenu && menu.slots.size() > 2) {
            arrowBetween(g, leftPos, topPos, Math.max(menu.slots.get(0).x, menu.slots.get(1).x) + 16, menu.slots.get(2));
        } else if (menu instanceof CartographyTableMenu && menu.slots.size() > 1) {
            Slot a = menu.slots.get(0);
            Slot b = menu.slots.get(1);
            plus(g, leftPos + a.x + 8, topPos + (Math.min(a.y, b.y) + 16 + Math.max(a.y, b.y)) / 2);
        }
    }

    private static void arrowBetween(GuiGraphicsExtractor g, int leftPos, int topPos, int fromX, Slot result) {
        int gap = result.x - fromX;
        int w = Math.min(24, gap - 8);
        if (w < 12) {
            return;
        }
        int cx = leftPos + (fromX + result.x) / 2;
        int cy = topPos + result.y + 8;
        arrow(g, cx - w / 2, cx + w / 2 + (w & 1), cy);
        arrowCx = cx;
        arrowCy = cy;
    }

    private static void arrow(GuiGraphicsExtractor g, int x0, int x1, int cy) {
        g.fill(x0, cy - 1, x1 - 6, cy + 2, FILL);
        for (int k = 0; k < 6; k++) {
            g.fill(x1 - 6 + k, cy - (5 - k), x1 - 5 + k, cy + (5 - k) + 1, FILL);
        }
    }

    private static void plus(GuiGraphicsExtractor g, int cx, int cy) {
        // Even sizes (10px long, 2px thick) so the plus is centred exactly on (cx, cy).
        g.fill(cx - 5, cy - 1, cx + 5, cy + 1, FILL);
        g.fill(cx - 1, cy - 5, cx + 1, cy - 1, FILL);
        g.fill(cx - 1, cy + 1, cx + 1, cy + 5, FILL);
    }
}
