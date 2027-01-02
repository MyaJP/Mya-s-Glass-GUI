package jp.mya.glassgui.client.lens;

import com.mojang.blaze3d.platform.Window;
import jp.mya.glassgui.client.HotbarLayout;
import net.minecraft.client.Minecraft;

/**
 * Motion of the slot highlight lens: it follows the hovered slot on a spring, stretches with speed,
 * swells while a mouse button is held and fades out when no slot is hovered.
 * Positions are screen space GUI pixels.
 */
public final class SlotLens {
    /** Half size of the resting lens in GUI pixels: a rounded square, the shape of a slot. */
    private static final SlotLens INSTANCE = new SlotLens(12f, 12f, 18f);
    /** The HUD hotbar's: a capsule wider than tall, like the selection of the iOS tab bar. */
    private static final SlotLens HOTBAR = new SlotLens(
            HotbarLayout.LENS_HALF_WIDTH, HotbarLayout.LENS_HALF_HEIGHT, HotbarLayout.PITCH);
    /** The lifted thumb of a slider on the settings screen: a capsule that sits exactly on the knob. */
    private static final SlotLens KNOB = new SlotLens(16f, 10f, 1000f);
    /** Corner radius of the resting lens in GUI pixels. */
    private static final float CORNER = 6f;

    public static SlotLens get() { return INSTANCE; }
    public static SlotLens hotbar() { return HOTBAR; }
    public static SlotLens knob() { return KNOB; }

    /** Puts the lens at a place, fully shown and without the spring: a slider thumb stays under the finger. */
    public void pin(float centerX, float centerY) {
        x = targetX = centerX;
        y = targetY = centerY;
        vx = vy = 0f;
        presence = 1f;
        press = 0f;
    }

    /** Sets a lens whose shape is worked out elsewhere: the hotbar's, by {@link HotbarMotion}. */
    public void pose(float centerX, float centerY, float halfW, float halfH, float shown, float moving,
                     float slotX, float slotY) {
        posed = true;
        x = centerX;
        y = centerY;
        posedHalfW = halfW;
        posedHalfH = halfH;
        presence = shown;
        posedMotion = moving;
        targetX = slotX;
        targetY = slotY;
    }

    /** Distance between the centres of neighbouring slots in GUI pixels. */
    private final float pitch;
    private final float restHalfW, restHalfH;
    private static final float OMEGA = 26f;
    private static final float ZETA = 0.78f;

    private boolean posed;
    private float posedHalfW, posedHalfH, posedMotion;

    private Object screen;
    private boolean targeted;
    private float targetX, targetY;
    private float x, y, vx, vy;
    private float presence, press;
    private float missing;
    private int screenWidth, screenHeight;

    private SlotLens(float halfW, float halfH, float slotPitch) {
        pitch = slotPitch;
        restHalfW = halfW;
        restHalfH = halfH;
    }

    /** Called while the screen is extracted, for the slot or recipe cell under the cursor. */
    public void target(float centerX, float centerY) {
        targetX = centerX;
        targetY = centerY;
        targeted = true;
    }

    /** Advances one frame; true when the lens has to be drawn. */
    public boolean update(Object currentScreen, float dt, boolean pressed) {
        if (screen != currentScreen) {
            screen = currentScreen;
            presence = press = 0f;
        }
        dt = Math.max(0f, Math.min(dt, 0.1f));
        // A resized window moves every slot: jump with them instead of gliding from the old place.
        Window window = Minecraft.getInstance().getWindow();
        if (screenWidth != window.getGuiScaledWidth() || screenHeight != window.getGuiScaledHeight()) {
            screenWidth = window.getGuiScaledWidth();
            screenHeight = window.getGuiScaledHeight();
            if (targeted) {
                x = targetX;
                y = targetY;
                vx = vy = 0f;
            } else {
                presence = 0f;
            }
        }
        if (targeted) {
            missing = 0f;
            if (presence < 0.02f) {
                x = targetX;
                y = targetY;
                vx = vy = 0f;
            }
        } else {
            missing += dt;
        }
        // A short grace period keeps it gliding across the gap between two slot groups.
        boolean wanted = targeted || missing < 0.09f;
        targeted = false;

        int steps = Math.max(1, (int) Math.ceil(dt * 240f));
        float h = dt / steps;
        for (int i = 0; i < steps; i++) {
            vx += (OMEGA * OMEGA * (targetX - x) - 2f * ZETA * OMEGA * vx) * h;
            vy += (OMEGA * OMEGA * (targetY - y) - 2f * ZETA * OMEGA * vy) * h;
            x += vx * h;
            y += vy * h;
        }
        presence = approach(presence, wanted ? 1f : 0f, dt, wanted ? 0.05f : 0.07f);
        press = approach(press, pressed ? 1f : 0f, dt, 0.05f);
        return presence > 0.02f;
    }

    private static float approach(float value, float target, float dt, float tau) {
        return value + (target - value) * (float) (1.0 - Math.exp(-dt / tau));
    }

    public float x() { return x; }
    public float y() { return y; }
    public float presence() { return presence; }
    /** The centre of the slot the lens is on or heading for: each slot's item is magnified about its own centre. */
    public float targetX() { return targetX; }
    public float targetY() { return targetY; }
    public float pitch() { return pitch; }
    public float radius() {
        float corner = this == KNOB || this == HOTBAR ? Math.min(halfWidth(), halfHeight()) : CORNER * scale();
        return Math.min(corner, Math.min(halfWidth(), halfHeight()));
    }

    /** How much the lens is stretched by moving, from 0 at rest to 1: what is on it bends only then. */
    public float motion() { return posed ? posedMotion : Math.min(1f, 0.7f * Math.abs(stretch(vx) - stretch(vy)) / 3f); }

    /** How far the items under the lens are magnified: a posed lens magnifies them as long as it is lifted. */
    public float magnify() { return posed ? 1f : motion(); }

    private float scale() { return (0.72f + 0.28f * presence) * (1f + 0.10f * press); }

    private static float stretch(float velocity) { return Math.min(7f, Math.abs(velocity) * 0.018f); }

    public float halfWidth() { return posed ? posedHalfW : restHalfW * scale() + 0.5f * stretch(vx) - 0.2f * stretch(vy); }

    public float halfHeight() { return posed ? posedHalfH : restHalfH * scale() + 0.5f * stretch(vy) - 0.2f * stretch(vx); }
}
