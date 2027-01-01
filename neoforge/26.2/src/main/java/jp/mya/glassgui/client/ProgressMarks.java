package jp.mya.glassgui.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.CartographyTableMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.inventory.Slot;

/**
 * The container backgrounds are skipped (replaced by glass), and in vanilla the crafting/anvil/etc. arrows and plus
 * signs are baked into those background textures. This redraws them between the (possibly moved) slots.
 */
public final class ProgressMarks {
    private static final int FILL = 0xA6FFFFFF;

    /** Centre of the arrow drawn this frame, or MIN_VALUE if none. */
    public static int arrowCx = Integer.MIN_VALUE;
    public static int arrowCy = Integer.MIN_VALUE;

    private ProgressMarks() {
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
        } else if (menu instanceof MerchantMenu && menu.slots.size() > 2) {
            arrowBetween(g, leftPos, topPos, menu.slots.get(1).x + 16, menu.slots.get(2));
        } else if (menu instanceof CartographyTableMenu && menu.slots.size() > 1) {
            Slot a = menu.slots.get(0);
            Slot b = menu.slots.get(1);
            plus(g, leftPos + a.x + 8, topPos + (Math.min(a.y, b.y) + 16 + Math.max(a.y, b.y)) / 2);
        }
    }

    /**
     * The result slot of an anvil / smithing table / grindstone whose recipe can't be made: some input slot holds an item
     * while the result slot (the last index) is empty. Its slot well is drawn with a red wash. Null otherwise.
     */
    public static Slot blockedResultSlot(AbstractContainerMenu menu) {
        int[] idx;
        if (menu instanceof AnvilMenu && menu.slots.size() > 2) {
            idx = new int[] {0, 1, 2};
        } else if (menu instanceof SmithingMenu && menu.slots.size() > 3) {
            idx = new int[] {0, 1, 2, 3};
        } else if (menu instanceof GrindstoneMenu && menu.slots.size() > 2) {
            idx = new int[] {0, 1, 2};
        } else if (menu instanceof MerchantMenu && menu.slots.size() > 2) {
            idx = new int[] {0, 1, 2};
        } else {
            return null;
        }
        Slot result = menu.slots.get(idx[idx.length - 1]);
        if (result.hasItem()) {
            return null;
        }
        for (int i = 0; i < idx.length - 1; i++) {
            if (menu.slots.get(idx[i]).hasItem()) {
                return result;
            }
        }
        return null;
    }

    /** The trade list's 10x9 arrow, in the same shape and colour as the others. */
    public static void small(GuiGraphicsExtractor g, int x, int y) {
        g.fill(x, y + 3, x + 5, y + 6, FILL);
        for (int k = 0; k < 5; k++) {
            g.fill(x + 5 + k, y + k, x + 6 + k, y + 9 - k, FILL);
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
