package jp.mya.glassgui.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Red wash for the recipe book's ghost slots ("missing ingredients"): one separate rounded square per slot, anti-aliased.
 * Ordinary slots get an 18px square (exactly one slot); the enlarged result slot
 * gets the 22px / radius 6 shape of the slot wells.
 */
public final class RedWash {
    private static final float ALPHA = 0.42f;
    private static final int RGB = 0xFF2D2D;

    private static int frame = Integer.MIN_VALUE;
    private static final List<float[]> DONE = new ArrayList<>();

    private RedWash() {
    }

    private static float box(float px, float py, float cx, float cy, float half, float radius) {
        float qx = Math.abs(px - cx) - (half - radius);
        float qy = Math.abs(py - cy) - (half - radius);
        float ox = Math.max(qx, 0f);
        float oy = Math.max(qy, 0f);
        return (float) Math.sqrt(ox * ox + oy * oy) + Math.min(Math.max(qx, qy), 0f) - radius;
    }

    public static void add(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1) {
        boolean big = (x1 - x0) > 16;
        add(g, (x0 + x1) / 2f, (y0 + y1) / 2f, big ? 11f : 9f, big ? 6f : 5f);
    }

    /** A rounded red square of the given half size, centred on (cx, cy). */
    public static void add(GuiGraphicsExtractor g, float cx, float cy, float half, float radius) {
        int fid = LiquidGlassUniforms.frameId;
        if (fid != frame) {
            frame = fid;
            DONE.clear();
        }
        for (float[] c : DONE) {
            if (c[0] == cx && c[1] == cy) {
                return;
            }
        }
        DONE.add(new float[] {cx, cy});

        double scale = 2.0;
        try {
            scale = Minecraft.getInstance().getWindow().getGuiScale();
        } catch (Throwable ignored) {
        }
        scale = Math.max(1.0, scale);

        int ox = (int) Math.floor(cx - half - 1);
        int oy = (int) Math.floor(cy - half - 1);
        int w = (int) Math.ceil((half * 2 + 3) * scale) + 1;
        int h = w;

        g.pose().pushMatrix();
        g.pose().translate(ox, oy);
        g.pose().scale((float) (1.0 / scale), (float) (1.0 / scale));
        for (int j = 0; j < h; j++) {
            float py = (float) (oy + (j + 0.5) / scale);
            int runStart = 0;
            int runAlpha = 0;
            for (int i = 0; i <= w; i++) {
                int a = 0;
                if (i < w) {
                    float px = (float) (ox + (i + 0.5) / scale);
                    float d = box(px, py, cx, cy, half, radius);
                    float cov = Math.max(0f, Math.min(1f, 0.5f - d * (float) scale));
                    a = Math.round(ALPHA * cov * 255f);
                }
                if (a != runAlpha || i == w) {
                    if (runAlpha > 0) {
                        g.fill(runStart, j, i, j + 1, (runAlpha << 24) | RGB);
                    }
                    runStart = i;
                    runAlpha = a;
                }
            }
        }
        g.pose().popMatrix();
    }
}
