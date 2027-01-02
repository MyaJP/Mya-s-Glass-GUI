package jp.mya.glassgui.client.lens;

/**
 * How the hotbar's selection moves, as the one of the iOS tab bar does: at rest a flat pill a little smaller than the
 * bar. A change of slot counts as a tap: the pill sets off, turns into the clear lens on the way, and is the pill again
 * on landing; its back end then runs past its place and the squeeze shows on the flat pill.
 * Where the values come from:
 * <ul>
 * <li>both ends in flight, and with them the stretch and the squeeze: springs fitted to the ends of one- and two-tab
 * taps recorded on an iPhone with iOS 27 (readings in shayann07/liquidglass, GlassTapRecoilTest), within 2.5 GUI px
 * of every reading after the first frame. That recording's pill is to its tab pitch what ours is to a slot;</li>
 * <li>when the pill turns clear: the same project's review/atlas/selector-2026-12-22;</li>
 * <li>lifting and dropping: the liquid lens springs read out of UIKitCore on the device (Innei's analysis; the lift
 * spring also in IOS-Fluid-Secret, iOS 27.2.1);</li>
 * <li>height in flight: liquid_glass_widgets (IndicatorJellyPhysics, logged from the UITabBar of the iOS 27
 * simulator), MIT.</li>
 * </ul>
 * No Minecraft classes, so that it can be run on its own.
 */
public final class HotbarMotion {
    /** Half size of the resting pill in GUI pixels. */
    private static final float REST_HALF_W = 13f, REST_HALF_H = 10f;
    /** From the resting pill on an end slot to the end of the bar. */
    private static final float BAR_MARGIN = 2f;
    /** The lens is up only while the selection is farther than this from its slot, in slots. */
    private static final float ARRIVED = 0.1f;
    /**
     * iOS stretches a one-tab tap about as far as a two-tab one, and a longer one no further, so the stretch is scaled
     * to that of a two-slot move. A one-slot move gets a little less than twice its own.
     */
    private static final float FARTHEST = 2f, MOST_SHARE = 1.7f;
    /** The most the width changes, in GUI pixels: what those taps reached. */
    private static final float MAX_STRETCH = 8.5f, MAX_SQUEEZE = 3f;

    private final float liftedHalfH, pitch;
    private final int lastSlot;

    /** The lens springs of _UILiquidLensView: it lifts fast with a small pop, and sinks back more slowly. */
    private static final float LIFT_PERIOD = 0.27f, LIFT_ZETA = 0.625f, DROP_PERIOD = 0.5f, DROP_ZETA = 0.7f;
    /** The pill is half turned into the clear lens 100 ms after the change, and fully by 133 ms. */
    private static final float CLEAR_AFTER = 0.067f, CLEAR_SPAN = 0.066f;
    /** It turns back over 100 ms once the selection has arrived. */
    private static final float BACK_SPAN = 0.1f;

    /** The end facing the destination, in slots. */
    private final Spring lead = new Spring(0.37f, 0.77f);
    /** The other end is the sum of a quick part and a slow one, which carries it past its place on landing. */
    private final Spring backQuick = new Spring(0.27f, 0.44f);
    private final Spring backSlow = new Spring(0.77f, 0.615f);
    private static final float QUICK_SHARE = 0.29f;

    private final Spring lift = new Spring(LIFT_PERIOD, LIFT_ZETA);
    /** These two only flatten the lens in flight. */
    private final Spring stretch = new Spring(0.41f, 0.85f);
    private final Spring flatten = new Spring(0.35f, 1f);

    private int target = -1;
    private float since;
    /** How far the selection has turned clear, and for how long it has been away from its slot. */
    private float aloft, clear;
    private boolean lifting, stretching, flattening;
    private float direction = 1f, pending;
    /** How much of the distance between the ends shows when the selection stretches, and when it is squeezed. */
    private float share = 1f, shareTarget = 1f, squeezeShare = 1f, squeezeTarget = 1f;
    private float x, halfW = REST_HALF_W, halfH = REST_HALF_H;

    public HotbarMotion(float liftedHalfH, float pitch, int slots) {
        this.liftedHalfH = liftedHalfH;
        this.pitch = pitch;
        this.lastSlot = slots - 1;
    }

    /** Advances one frame toward the selected slot. */
    public void update(int slot, float dt) {
        if (target < 0) {
            target = slot;
            lead.jump(slot);
            backQuick.jump(slot);
            backSlow.jump(slot);
        } else if (slot != target) {
            select(slot);
        }
        dt = Math.max(0f, Math.min(dt, 0.1f));
        int steps = Math.max(1, (int) Math.ceil(dt * 480f));
        float h = dt / steps;
        for (int i = 0; i < steps; i++) {
            since += h;
            if (stretching && since >= 0.12f) {
                stretching = false;
                stretch.aim(0f, 0.325f, 1f);
            }
            if (flattening && since >= 0.28f) {
                flattening = false;
                flatten.aim(0f, 0.20f, 1f);
            }
            boolean away = Math.abs((lead.value + back()) / 2f - target) > ARRIVED;
            if (away != lifting) {
                lifting = away;
                lift.aim(away ? 1f : 0f, away ? LIFT_PERIOD : DROP_PERIOD, away ? LIFT_ZETA : DROP_ZETA);
            }
            if (away) {
                aloft += h;
                clear = Math.max(clear, Math.min(1f, Math.max(0f, (aloft - CLEAR_AFTER) / CLEAR_SPAN)));
            } else {
                aloft = 0f;
                clear = Math.max(0f, clear - h / BACK_SPAN);
            }
            share += (shareTarget - share) * Math.min(1f, h / 0.05f);
            squeezeShare += (squeezeTarget - squeezeShare) * Math.min(1f, h / 0.05f);
            lead.step(h);
            backQuick.step(h);
            backSlow.step(h);
            lift.step(h);
            stretch.step(h);
            flatten.step(h);
        }
        shape();
    }

    private float back() {
        return QUICK_SHARE * backQuick.value + (1f - QUICK_SHARE) * backSlow.value;
    }

    private void select(int slot) {
        float rear = back();
        float heading = Math.signum(slot - (lead.value + rear) / 2f);
        if (heading != 0f) {
            stretch.aim(heading * 0.19f, 0.41f, 0.85f);
            flatten.aim(0.04f, 0.35f, 1f);
            stretching = flattening = true;
        }
        // A reversal takes effect only once the two ends have crossed, or it would squeeze from the wrong side.
        float way = Math.signum(slot - rear);
        pending = 0f;
        if (way != 0f && way != direction) {
            if ((lead.value - rear) * way >= 0f) {
                direction = way;
            } else {
                pending = way;
            }
        }
        float distance = Math.max(Math.abs(slot - rear), 1f);
        shareTarget = Math.min(MOST_SHARE, FARTHEST / distance);
        squeezeTarget = Math.min(1f, FARTHEST / distance);
        target = slot;
        lead.target = backQuick.target = backSlow.target = slot;
        since = 0f;
    }

    private void shape() {
        float rear = back();
        if (pending != 0f && (lead.value - rear) * pending >= 0f) {
            direction = pending;
            pending = 0f;
        }
        // Between the two ends: positive stretches the selection, negative squeezes it.
        float spread = (lead.value - rear) * direction * pitch;
        spread *= spread > 0f ? share : squeezeShare;
        spread = Math.max(-MAX_SQUEEZE, Math.min(MAX_STRETCH, spread));
        // The front end goes where its spring says; the other one trails it by that much.
        float front = lead.value * pitch + direction * REST_HALF_W;
        float rearEnd = front - direction * (2f * REST_HALF_W + spread);
        float left = Math.min(front, rearEnd);
        float right = Math.max(front, rearEnd);
        // Neither end leaves the bar.
        left = Math.max(left, -REST_HALF_W - BAR_MARGIN);
        right = Math.min(right, lastSlot * pitch + REST_HALF_W + BAR_MARGIN);
        float height = 1f - 0.55f * Math.abs(stretch.value) - flatten.value;
        // A squeezed lens bulges.
        height *= 1f + 1.15f * Math.max(0f, -spread) / (2f * REST_HALF_W);
        float h = REST_HALF_H + (liftedHalfH - REST_HALF_H) * lift.value;
        x = (left + right) / 2f;
        halfW = (right - left) / 2f;
        halfH = Math.min(liftedHalfH, h * Math.max(height, 0.05f));
    }

    /** Centre of the selection, in GUI pixels from the centre of the first slot. */
    public float x() { return x; }
    public float halfWidth() { return halfW; }
    public float halfHeight() { return halfH; }
    /** How far the lens is lifted out of the pill, 0 to 1. */
    public float lift() { return Math.max(0f, Math.min(1f, lift.value)); }
    /** How much of the resting pill shows: all of it as it sets off, none while the lens is clear. */
    public float restAlpha() { return 1f - clear; }

    private static final class Spring {
        float value, velocity, target;
        private float omega, zeta;

        Spring(float period, float zeta) {
            tune(period, zeta);
        }

        private void tune(float period, float zeta) {
            this.omega = (float) (2.0 * Math.PI / period);
            this.zeta = zeta;
        }

        void aim(float to, float period, float zeta) {
            tune(period, zeta);
            target = to;
        }

        void jump(float to) {
            value = target = to;
            velocity = 0f;
        }

        void step(float h) {
            velocity += (omega * omega * (target - value) - 2f * zeta * omega * velocity) * h;
            value += velocity * h;
        }
    }
}
