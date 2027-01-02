package jp.mya.glassgui.client.lens;

/**
 * How the hotbar's selection moves, as the one of the iOS tab bar does: at rest a flat pill a little smaller than the
 * lens; on a change it lifts into the lens, slides over on a spring, stretches ahead, squeezes as it lands and settles
 * back into the pill. Values: liquid_glass_widgets (IndicatorJellyPhysics, read from iOS 27 UIKit), MIT.
 * No Minecraft classes, so that it can be run on its own.
 */
public final class HotbarMotion {
    /** Half size of the resting pill in GUI pixels. */
    private static final float REST_HALF_W = 13f, REST_HALF_H = 10f;
    /** Seconds the lens stays lifted after a change, even once it has arrived. */
    private static final float LIFTED_FOR = 0.42f;
    /**
     * The most a landing may squeeze the lens: what iOS does after a move of four tabs. A hotbar move can be twice as far,
     * from one end to the other, which would stand the lens on end.
     */
    private static final float MAX_SQUEEZE = 0.2f;

    private final float liftedHalfW, liftedHalfH, pitch;
    private final int lastSlot;

    /** Position in slots. */
    private final Spring position = new Spring(0.35f, 0.85f);
    /** A slower follower: where it runs past the position, the lens is squeezed by that much. */
    private final Spring trail = new Spring(0.66f, 0.69f);
    private final Spring lift = new Spring(0.30f, 0.85f);
    /** The edge facing the destination pulled ahead, as a share of the width. */
    private final Spring stretch = new Spring(0.41f, 0.85f);
    private final Spring flatten = new Spring(0.35f, 1f);

    private int target = -1;
    private float since;
    private boolean stretching, flattening;
    private float direction = 1f, pending;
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
            since = LIFTED_FOR;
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
            lift.target = since < LIFTED_FOR || Math.abs(position.value - target) > 0.1f ? 1f : 0f;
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
        float overshoot = (trail.value - lead) * direction;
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
        // At the ends of the bar the leading edge stays on the last slot.
        if (direction > 0f) {
            right -= Math.max(0f, lead - lastSlot + right);
        } else {
            left += Math.max(0f, -lead - left);
        }
        float w = REST_HALF_W + (liftedHalfW - REST_HALF_W) * lift.value;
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
    /**
     * How much of the resting pill shows. It fades against the lens over half the lift: faster, and there is a moment
     * while settling with next to nothing to show which slot is selected.
     */
    public float restAlpha() { return Math.max(0f, 1f - lift() / 0.5f); }
    /**
     * How fast the selection is going, 0 to 1: the items under the lens bend only then. Landed, a squeezed lens would
     * smear them.
     */
    public float moving() { return Math.min(1f, Math.abs(position.velocity) / 6f); }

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
