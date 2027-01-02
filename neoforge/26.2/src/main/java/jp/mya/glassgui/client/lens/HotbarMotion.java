package jp.mya.glassgui.client.lens;

/**
 * How the hotbar's selection moves, as the one of the iOS tab bar does: at rest a flat pill a little smaller than the
 * lens. A change of slot counts as a tap: the pill starts off, turns into the clear lens on the way, slides over on a
 * spring while stretching ahead, and is the pill again on landing; the squeeze of the landing runs on the flat pill.
 * Where the values come from:
 * <ul>
 * <li>lifting and dropping: the liquid lens springs read out of UIKitCore on the device (Innei's analysis; the lift
 * spring also in IOS-Fluid-Secret, iOS 27.2.1);</li>
 * <li>travel, and when the pill turns clear and back: a two-tab tap recorded on an iPhone with iOS 27 (numbers
 * published by shayann07/liquidglass, review/atlas/selector-2026-12-22);</li>
 * <li>stretch, squeeze and the rules: liquid_glass_widgets (IndicatorJellyPhysics, logged from the UITabBar of the
 * iOS 27 simulator), MIT.</li>
 * </ul>
 * No Minecraft classes, so that it can be run on its own.
 */
public final class HotbarMotion {
    /** Half size of the resting pill in GUI pixels. */
    private static final float REST_HALF_W = 13f, REST_HALF_H = 10f;
    /** The lens is up only while the selection is farther than this from its slot, in slots. */
    private static final float ARRIVED = 0.1f;
    /**
     * How much of the follower's overshoot becomes squeeze, so that a move of 1, 2 or 4 slots narrows the selection to
     * what was measured on iOS: 0.96, 0.93 and 0.85 of its width. The library goes deeper than that on purpose.
     */
    private static final float SQUEEZE_SHARE = 0.76f;
    /**
     * The longest move iOS was measured on, in slots: end to end on its widest tab bar. A hotbar move can be twice as
     * long, and squeezes no more than this one.
     */
    private static final float FARTHEST = 4f;
    private static final float MAX_SQUEEZE = 0.15f;

    private final float liftedHalfW, liftedHalfH, pitch;
    private final int lastSlot;

    /** The lens springs of _UILiquidLensView: it lifts fast with a small pop, and sinks back more slowly. */
    private static final float LIFT_PERIOD = 0.27f, LIFT_ZETA = 0.625f, DROP_PERIOD = 0.5f, DROP_ZETA = 0.7f;

    /** The pill is half turned into the clear lens 100 ms after the change, and fully by 133 ms. */
    private static final float CLEAR_AFTER = 0.067f, CLEAR_SPAN = 0.066f;
    /** It turns back from 50 ms after arriving, over 100 ms: the pill again about 330 ms after a two-slot tap. */
    private static final float BACK_AFTER = 0.05f, BACK_SPAN = 0.1f;

    /** Position in slots. */
    private final Spring position = new Spring(0.32f, 0.87f);
    /** A slower follower: where it runs past the position, the lens is squeezed by that much. */
    private final Spring trail = new Spring(0.66f, 0.69f);
    private final Spring lift = new Spring(LIFT_PERIOD, LIFT_ZETA);
    /** The edge facing the destination pulled ahead, as a share of the width. */
    private final Spring stretch = new Spring(0.41f, 0.85f);
    private final Spring flatten = new Spring(0.35f, 1f);

    private int target = -1;
    private float since;
    /** How long the selection has been away from its slot, and back on it; how far the pill has turned clear. */
    private float aloft, landed, clear;
    private boolean lifting, stretching, flattening;
    private float direction = 1f, pending;
    private float squeezeShare = SQUEEZE_SHARE;
    private float x, halfW = REST_HALF_W, halfH = REST_HALF_H;

    public HotbarMotion(float liftedHalfW, float liftedHalfH, float pitch, int slots) {
        this.liftedHalfW = liftedHalfW;
        this.liftedHalfH = liftedHalfH;
        this.pitch = pitch;
        this.lastSlot = slots - 1;
    }

    /** Advances one frame toward the selected slot. */
    public void update(int slot, float dt) {
        if (target < 0) {
            target = slot;
            position.jump(slot);
            trail.jump(slot);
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
            boolean away = Math.abs(position.value - target) > ARRIVED;
            if (away != lifting) {
                lifting = away;
                lift.aim(away ? 1f : 0f, away ? LIFT_PERIOD : DROP_PERIOD, away ? LIFT_ZETA : DROP_ZETA);
            }
            if (away) {
                aloft += h;
                landed = 0f;
                clear = Math.max(clear, Math.min(1f, Math.max(0f, (aloft - CLEAR_AFTER) / CLEAR_SPAN)));
            } else {
                aloft = 0f;
                landed += h;
                if (landed > BACK_AFTER) {
                    clear = Math.max(0f, clear - h / BACK_SPAN);
                }
            }
            position.step(h);
            trail.step(h);
            lift.step(h);
            stretch.step(h);
            flatten.step(h);
        }
        shape();
    }

    private void select(int slot) {
        float heading = Math.signum(slot - position.value);
        if (heading != 0f) {
            stretch.aim(heading * 0.19f, 0.41f, 0.85f);
            flatten.aim(0.04f, 0.35f, 1f);
            stretching = flattening = true;
        }
        // A reversal takes effect only once the follower is behind again, or it would squeeze from the wrong side.
        float way = Math.signum(slot - trail.value);
        pending = 0f;
        if (way != 0f && way != direction) {
            if ((position.value - trail.value) * way >= 0f) {
                direction = way;
            } else {
                pending = way;
            }
        }
        // Scaled rather than only capped, so that a long move still swells and recovers smoothly.
        squeezeShare = SQUEEZE_SHARE * Math.min(1f, FARTHEST / Math.max(Math.abs(slot - trail.value), 1f));
        target = slot;
        position.target = slot;
        trail.target = slot;
        since = 0f;
    }

    private void shape() {
        float lead = position.value;
        if (pending != 0f && (lead - trail.value) * pending >= 0f) {
            direction = pending;
            pending = 0f;
        }
        // Movement of each edge as a share of the width, positive to the right.
        float right = Math.max(stretch.value, 0f);
        float left = Math.min(stretch.value, 0f);
        float height = 1f - 0.55f * Math.abs(stretch.value) - flatten.value;
        float overshoot = (trail.value - lead) * direction * squeezeShare;
        if (overshoot > 0f) {
            // The squeeze comes almost entirely from the trailing side, and the lens bulges.
            float squish = Math.min(overshoot, MAX_SQUEEZE);
            if (direction > 0f) {
                left += squish * 0.975f;
                right -= squish * 0.025f;
            } else {
                right -= squish * 0.975f;
                left += squish * 0.025f;
            }
            height *= 1f + 1.15f * squish;
        }
        float w = REST_HALF_W + (liftedHalfW - REST_HALF_W) * lift.value;
        // At the ends of the bar the leading edge stays where it rests on the last slot.
        if (direction > 0f) {
            right -= Math.max(0f, (lead - lastSlot) * pitch + right * 2f * w) / (2f * w);
        } else {
            left += Math.max(0f, -lead * pitch - left * 2f * w) / (2f * w);
        }
        float h = REST_HALF_H + (liftedHalfH - REST_HALF_H) * lift.value;
        x = lead * pitch + (right + left) * w;
        halfW = w * Math.max(1f + right - left, 0.05f);
        halfH = h * Math.max(height, 0.05f);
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
