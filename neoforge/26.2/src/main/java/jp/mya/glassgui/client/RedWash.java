package jp.mya.glassgui.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Red wash for the recipe book's ghost slots ("missing ingredients"). Each slot is the same 22px rounded square as the
 * slot wells (radius 6); neighbouring ones are joined with a smooth union, and an overlap is painted only once
 * (every new rect tops the pixel up from the old union coverage to the new one, so nothing gets darker).
 */
public final class RedWash {
    private static final float SIZE = 22f;
    private static final float RADIUS = 6f;
    private static final float SMOOTH = 5f;     // gui px, how far the joins between neighbours bulge
    private static final float ALPHA = 0.42f;
    private static final int RGB = 0xFF2D2D;

    private static int frame = Integer.MIN_VALUE;
    private static final List<float[]> CENTRES = new ArrayList<>();

    private RedWash() {
    }

    private static float box(float px, float py, float cx, float cy) {
        float hx = SIZE / 2f - RADIUS;
        float qx = Math.abs(px - cx) - hx;
        float qy = Math.abs(py - cy) - hx;
        float ox = Math.max(qx, 0f);
        float oy = Math.max(qy, 0f);
        return (float) Math.sqrt(ox * ox + oy * oy) + Math.min(Math.max(qx, qy), 0f) - RADIUS;
    }

    private static float smin(float a, float b) {
        float h = Math.max(0f, Math.min(1f, 0.5f + 0.5f * (a - b) / SMOOTH));
        return a + (b - a) * h - SMOOTH * h * (1f - h);
    }

    /** Distance to the smooth union of the first {@code n} rects. */
    private static float field(float px, float py, int n) {
        float d = 1e6f;
        for (int i = 0; i < n; i++) {
            float[] c = CENTRES.get(i);
            d = smin(d, box(px, py, c[0], c[1]));
        }
        return d;
    }

    public static void add(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1) {
        int fid = LiquidGlassUniforms.frameId;
        if (fid != frame) {
            frame = fid;
            CENTRES.clear();
        }
        float cx = (x0 + x1) / 2f;
        float cy = (y0 + y1) / 2f;
        for (float[] c : CENTRES) {
            if (c[0] == cx && c[1] == cy) {
                return;
            }
        }
        CENTRES.add(new float[] {cx, cy});
        int n = CENTRES.size();

        double scale = 2.0;
        try {
            scale = Minecraft.getInstance().getWindow().getGuiScale();
        } catch (Throwable ignored) {
        }
        scale = Math.max(1.0, scale);

        float reach = SIZE / 2f + SMOOTH + 1f;
        int ox = (int) Math.floor(cx - reach);
        int oy = (int) Math.floor(cy - reach);
        int w = (int) Math.ceil(reach * 2 * scale) + 2;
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
                    float dNew = field(px, py, n);
                    float covNew = Math.max(0f, Math.min(1f, 0.5f - dNew * (float) scale));
                    if (covNew > 0f) {
                        float covOld = 0f;
                        if (n > 1) {
                            float dOld = field(px, py, n - 1);
                            covOld = Math.max(0f, Math.min(1f, 0.5f - dOld * (float) scale));
                        }
                        float ao = ALPHA * covOld;
                        float an = ALPHA * covNew;
                        if (an > ao) {
                            float e = (an - ao) / (1f - ao);
                            a = Math.round(e * 255f);
                        }
                    }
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
