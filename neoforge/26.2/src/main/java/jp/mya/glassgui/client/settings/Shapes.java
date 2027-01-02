package jp.mya.glassgui.client.settings;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/**
 * Anti-aliased rounded rectangles for the flat parts of the settings screen (tracks, switches, knobs, pills).
 * Coordinates are framebuffer pixels: the caller scales the pose by 1 / GUI scale, so edges stay sharp.
 * Corners are generated once per size.
 */
public final class Shapes {
    private static final Map<Integer, Identifier> CORNERS = new HashMap<>();
    private static final Map<Long, Identifier> CAPSULES = new HashMap<>();

    private Shapes() {}

    /** A capsule (circular ends) when {@code radius} reaches half the height. */
    public static void round(GuiGraphicsExtractor g, int x, int y, int w, int h, float radius, int argb) {
        draw(g, x, y, w, h, radius, false, argb);
    }

    /**
     * A capsule with continuous curvature, as the glass draws one (sdgBox in liquid_glass_gui.fsh): the ends ease out
     * of the long side, starting 1.28 half-heights from the tip. One texture per size.
     */
    public static void capsule(GuiGraphicsExtractor g, int x, int y, int w, int h, int argb) {
        if (w <= 0 || h <= 0 || (argb >>> 24) == 0) {
            return;
        }
        long key = (long) w << 32 | h;
        Identifier id = CAPSULES.get(key);
        if (id == null) {
            NativeImage image = new NativeImage(w, h, false);
            for (int j = 0; j < h; j++) {
                for (int i = 0; i < w; i++) {
                    double dist = capsuleDistance(Math.abs(i + 0.5 - w / 2.0), Math.abs(j + 0.5 - h / 2.0), w / 2.0, h / 2.0);
                    int a = (int) Math.round(255.0 * Math.clamp(0.5 - dist, 0.0, 1.0));
                    image.setPixel(i, j, (a << 24) | 0xFFFFFF);
                }
            }
            id = Identifier.fromNamespaceAndPath("mya_glass_gui", "settings/capsule_" + w + "x" + h);
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> "mya_glass_gui capsule", image));
            CAPSULES.put(key, id);
        }
        g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, 0, 0, w, h, w, h, argb);
    }

    /** Distance from the edge of a continuous capsule, negative inside; {@code ax, ay} from its centre, both positive. */
    static double capsuleDistance(double ax, double ay, double halfW, double halfH) {
        double shortHalf = Math.min(halfW, halfH);
        double longHalf = Math.max(halfW, halfH);
        if (longHalf <= shortHalf * 1.001) {
            return Math.hypot(ax, ay) - shortHalf;
        }
        double along = halfW > halfH ? ax : ay;
        double across = halfW > halfH ? ay : ax;
        double ext = Math.min(shortHalf * 1.28, longHalf);
        double power = ext / shortHalf;
        double into = Math.max(along - (longHalf - ext), 0.0);
        double t = Math.max(into / ext, 1e-6);
        double sx = t < 1.0 ? shortHalf * Math.pow(t, power) : shortHalf + (into - ext);
        double slope = t < 1.0 ? Math.pow(t, power - 1.0) : 1.0;
        double length = Math.hypot(sx, across);
        // The field is flatter than a true distance where the curve leaves the straight side; undo that for a sharp edge.
        double gradient = Math.hypot(sx * slope, across) / Math.max(length, 1e-6);
        return (length - shortHalf) / Math.max(gradient, 0.5);
    }

    /** A rounded rectangle with the continuous corner used on the glass (it starts earlier than a circular arc). */
    static void smooth(GuiGraphicsExtractor g, int x, int y, int w, int h, float radius, int argb) {
        draw(g, x, y, w, h, radius, true, argb);
    }

    private static void draw(GuiGraphicsExtractor g, int x, int y, int w, int h, float radius, boolean continuous, int argb) {
        if (w <= 0 || h <= 0 || (argb >>> 24) == 0) {
            return;
        }
        int half = Math.min(w, h) / 2;
        float r = Math.max(0f, Math.min(radius, half));
        int rc = continuous ? Math.min(Math.round(r * 1.28f), half) : Math.round(r);
        if (rc < 1) {
            g.fill(x, y, x + w, y + h, argb);
            return;
        }
        float exponent = continuous ? 2f + 0.67f * Math.clamp((rc / Math.max(r, 1e-6f) - 1f) / 0.28f, 0f, 1f) : 2f;
        Identifier id = corner(rc, exponent);
        int size = rc * 2;
        for (int side = 0; side < 4; side++) {
            boolean right = (side & 1) != 0;
            boolean bottom = (side & 2) != 0;
            g.blit(RenderPipelines.GUI_TEXTURED, id, right ? x + w - rc : x, bottom ? y + h - rc : y,
                    right ? rc : 0, bottom ? rc : 0, rc, rc, size, size, argb);
        }
        if (w > size) {
            g.fill(x + rc, y, x + w - rc, y + h, argb);
        }
        if (h > size) {
            g.fill(x, y + rc, x + rc, y + h - rc, argb);
            g.fill(x + w - rc, y + rc, x + w, y + h - rc, argb);
        }
    }

    private static Identifier corner(int rc, float exponent) {
        int key = rc * 1000 + Math.round(exponent * 100f);
        Identifier known = CORNERS.get(key);
        if (known != null) {
            return known;
        }
        NativeImage image = new NativeImage(rc * 2, rc * 2, false);
        for (int j = 0; j < rc * 2; j++) {
            for (int i = 0; i < rc * 2; i++) {
                double qx = Math.abs(i + 0.5 - rc);
                double qy = Math.abs(j + 0.5 - rc);
                double dist = Math.pow(Math.pow(qx, exponent) + Math.pow(qy, exponent), 1.0 / exponent) - rc;
                int a = (int) Math.round(255.0 * Math.clamp(0.5 - dist, 0.0, 1.0));
                image.setPixel(i, j, (a << 24) | 0xFFFFFF);
            }
        }
        Identifier id = Identifier.fromNamespaceAndPath("mya_glass_gui", "settings/corner_" + key);
        Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> "mya_glass_gui corner " + key, image));
        CORNERS.put(key, id);
        return id;
    }
}
