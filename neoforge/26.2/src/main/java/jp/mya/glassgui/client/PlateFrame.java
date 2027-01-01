package jp.mya.glassgui.client;

/** Per-frame flag: container glass plates already drawn at the start of the background stratum. */
public final class PlateFrame {
    public static boolean drawn;
    /** Screen-space top and bottom of the last big container plate; bottom <= top when there is none. */
    public static int top, bottom;

    private PlateFrame() {
    }
}
