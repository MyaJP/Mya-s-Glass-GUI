package jp.mya.glassgui;

/**
 * ガラス風の見た目を「半透明の塗りつぶし」だけで描く部分（Minecraft のクラスは使わない）。
 * 角丸は1行ずつ幅を変えた塗りつぶし、ふちの光は1ピクセルの線で作る。
 */
public final class Glass {
    public static final String MOD_ID = "mya_glass_gui";

    /** 矩形を塗りつぶす係（バージョンごとに作る） */
    public interface Painter {
        void fill(int x0, int y0, int x1, int y1, int z, int argb);
    }

    public enum State { NORMAL, HOT, OFF }

    private Glass() {}

    // ------------------------------------------------------------ colour helpers

    static int argb(int a, int r, int g, int b) {
        return (a & 255) << 24 | (r & 255) << 16 | (g & 255) << 8 | (b & 255);
    }

    static int lerp(int c0, int c1, float t) {
        int a = (int) (((c0 >>> 24) & 255) + (((c1 >>> 24) & 255) - ((c0 >>> 24) & 255)) * t);
        int r = (int) (((c0 >>> 16) & 255) + (((c1 >>> 16) & 255) - ((c0 >>> 16) & 255)) * t);
        int g = (int) (((c0 >>> 8) & 255) + (((c1 >>> 8) & 255) - ((c0 >>> 8) & 255)) * t);
        int b = (int) ((c0 & 255) + ((c1 & 255) - (c0 & 255)) * t);
        return argb(a, r, g, b);
    }

    /** 上の端からd行目で、角の丸みのために内側へ削る幅 */
    static int inset(int d, int r) {
        if (d >= r) return 0;
        double dy = r - (d + 0.5);
        double dx = Math.sqrt(Math.max(0.0, (double) r * r - dy * dy));
        return (int) Math.round(r - dx);
    }

    private static int rowInset(int i, int h, int r) {
        return inset(Math.min(i, h - 1 - i), r);
    }

    // ------------------------------------------------------------ basic shapes

    /** 角丸の塗りつぶし（上から下へ色が変わる） */
    static void body(Painter p, int x, int y, int w, int h, int r, int z, int top, int bottom) {
        for (int i = 0; i < h; i++) {
            int in = rowInset(i, h, r);
            float t = h <= 1 ? 0f : (float) i / (h - 1);
            p.fill(x + in, y + i, x + w - in, y + i + 1, z, lerp(top, bottom, t));
        }
    }

    /** 角丸の1ピクセルのふち（上から下へ色が変わる） */
    static void rim(Painter p, int x, int y, int w, int h, int r, int z, int top, int bottom) {
        for (int i = 0; i < h; i++) {
            int in = rowInset(i, h, r);
            float t = h <= 1 ? 0f : (float) i / (h - 1);
            int c = lerp(top, bottom, t);
            if (i == 0 || i == h - 1) {
                p.fill(x + in, y + i, x + w - in, y + i + 1, z, c);
            } else {
                int prev = rowInset(i - 1, h, r);
                int next = rowInset(i + 1, h, r);
                int ext = Math.max(1, Math.max(prev, next) - in + 1);
                p.fill(x + in, y + i, x + in + ext, y + i + 1, z, c);
                p.fill(x + w - in - ext, y + i, x + w - in, y + i + 1, z, c);
            }
        }
    }

    private static int radius(int w, int h, int max) {
        return Math.max(1, Math.min(Math.min(w, h) / 2, max));
    }

    // ------------------------------------------------------------ pieces

    /** 入れ物（チェスト、かまど、作業台など）の大きな板 */
    public static void panel(Painter p, int x, int y, int w, int h, int z) {
        int r = radius(w, h, 6);
        body(p, x, y, w, h, r, z, argb(0xB8, 0xF4, 0xF8, 0xFF), argb(0x9C, 0xD8, 0xE4, 0xF6));
        rim(p, x, y, w, h, r, z, argb(0xE8, 0xFF, 0xFF, 0xFF), argb(0x6C, 0xFF, 0xFF, 0xFF));
    }

    /** スロットのくぼみ（18x18、左上は x-1,y-1） */
    public static void slot(Painter p, int x, int y, int z) {
        body(p, x, y, 18, 18, 3, z, argb(0x5C, 0x1C, 0x28, 0x40), argb(0x40, 0x2C, 0x3C, 0x5C));
        rim(p, x, y, 18, 18, 3, z, argb(0x58, 0x00, 0x00, 0x10), argb(0x98, 0xFF, 0xFF, 0xFF));
    }

    public static void button(Painter p, int x, int y, int w, int h, int z, State s) {
        int r = radius(w, h, 7);
        switch (s) {
            case HOT -> {
                body(p, x, y, w, h, r, z, argb(0x58, 0x14, 0x20, 0x38), argb(0x58, 0x14, 0x20, 0x38));
                body(p, x, y, w, h, r, z, argb(0x74, 0xFF, 0xFF, 0xFF), argb(0x34, 0xE4, 0xF0, 0xFF));
                rim(p, x, y, w, h, r, z, argb(0xFA, 0xFF, 0xFF, 0xFF), argb(0xA0, 0xFF, 0xFF, 0xFF));
            }
            case OFF -> {
                body(p, x, y, w, h, r, z, argb(0x30, 0x14, 0x18, 0x24), argb(0x30, 0x14, 0x18, 0x24));
                body(p, x, y, w, h, r, z, argb(0x1C, 0xC0, 0xC8, 0xD8), argb(0x0C, 0xC0, 0xC8, 0xD8));
                rim(p, x, y, w, h, r, z, argb(0x58, 0xFF, 0xFF, 0xFF), argb(0x28, 0xFF, 0xFF, 0xFF));
            }
            default -> {
                body(p, x, y, w, h, r, z, argb(0x50, 0x14, 0x20, 0x38), argb(0x50, 0x14, 0x20, 0x38));
                body(p, x, y, w, h, r, z, argb(0x48, 0xFF, 0xFF, 0xFF), argb(0x14, 0xE4, 0xF0, 0xFF));
                rim(p, x, y, w, h, r, z, argb(0xC8, 0xFF, 0xFF, 0xFF), argb(0x58, 0xFF, 0xFF, 0xFF));
            }
        }
    }

    /** 文字入力欄、スライダーの溝 */
    public static void field(Painter p, int x, int y, int w, int h, int z, boolean focused) {
        int r = radius(w, h, 5);
        body(p, x, y, w, h, r, z, argb(0x98, 0x04, 0x08, 0x14), argb(0x7C, 0x08, 0x10, 0x20));
        if (focused) {
            rim(p, x, y, w, h, r, z, argb(0xFF, 0xA8, 0xD4, 0xFF), argb(0xD0, 0x78, 0xB8, 0xFF));
        } else {
            rim(p, x, y, w, h, r, z, argb(0x70, 0xFF, 0xFF, 0xFF), argb(0x44, 0xFF, 0xFF, 0xFF));
        }
    }

    /** スライダーのつまみ */
    public static void handle(Painter p, int x, int y, int w, int h, int z, boolean hot) {
        int r = radius(w, h, 5);
        body(p, x, y, w, h, r, z, argb(hot ? 0xE4 : 0xC8, 0xFF, 0xFF, 0xFF), argb(hot ? 0xA8 : 0x88, 0xD8, 0xE6, 0xFA));
        rim(p, x, y, w, h, r, z, argb(0xFF, 0xFF, 0xFF, 0xFF), argb(0xB0, 0xFF, 0xFF, 0xFF));
    }

    /** ホットバー全体（182x22） */
    public static void hotbar(Painter p, int x, int y, int w, int h, int z) {
        int r = radius(w, h, 8);
        body(p, x, y, w, h, r, z, argb(0x88, 0x0C, 0x12, 0x20), argb(0x78, 0x08, 0x0C, 0x18));
        body(p, x, y, w, h, r, z, argb(0x26, 0xFF, 0xFF, 0xFF), argb(0x04, 0xFF, 0xFF, 0xFF));
        rim(p, x, y, w, h, r, z, argb(0xA8, 0xFF, 0xFF, 0xFF), argb(0x40, 0xFF, 0xFF, 0xFF));
    }

    /** 選んでいるスロット（24x23） */
    public static void selection(Painter p, int x, int y, int w, int h, int z) {
        int r = radius(w, h, 6);
        body(p, x, y, w, h, r, z, argb(0x60, 0xFF, 0xFF, 0xFF), argb(0x30, 0xDC, 0xEC, 0xFF));
        rim(p, x, y, w, h, r, z, argb(0xFF, 0xFF, 0xFF, 0xFF), argb(0xB4, 0xFF, 0xFF, 0xFF));
    }

    /** ツールチップ */
    public static void tooltip(Painter p, int x, int y, int w, int h, int z) {
        int r = radius(w, h, 4);
        body(p, x, y, w, h, r, z, argb(0xE8, 0x16, 0x1A, 0x2A), argb(0xDC, 0x10, 0x12, 0x20));
        rim(p, x, y, w, h, r, z, argb(0x9C, 0xFF, 0xFF, 0xFF), argb(0x44, 0xFF, 0xFF, 0xFF));
    }

    // ------------------------------------------------------------ routing

    /**
     * 本家のスプライト（widget/button など）を、ガラスで描き直す。
     * 描いたら true（本家の描画は止める）。知らないスプライトなら false。
     */
    public static boolean sprite(Painter p, String path, int x, int y, int w, int h, int z) {
        switch (path) {
            case "widget/button" -> button(p, x, y, w, h, z, State.NORMAL);
            case "widget/button_highlighted" -> button(p, x, y, w, h, z, State.HOT);
            case "widget/button_disabled" -> button(p, x, y, w, h, z, State.OFF);
            case "widget/slider", "widget/slider_highlighted" -> field(p, x, y, w, h, z, false);
            case "widget/slider_handle" -> handle(p, x, y, w, h, z, false);
            case "widget/slider_handle_highlighted" -> handle(p, x, y, w, h, z, true);
            case "widget/text_field" -> field(p, x, y, w, h, z, false);
            case "widget/text_field_highlighted" -> field(p, x, y, w, h, z, true);
            case "hud/hotbar" -> hotbar(p, x, y, w, h, z);
            case "hud/hotbar_selection" -> selection(p, x, y, w, h, z);
            case "tooltip/background" -> tooltip(p, x, y, w, h, z);
            case "tooltip/frame" -> { /* 枠は描かない（背景のふちで済ませる） */ }
            default -> {
                return false;
            }
        }
        return true;
    }

    /** 入れ物の画面の「背景の大きな絵」かどうか（右半分の矢印や炎などの小さな絵は含めない） */
    public static boolean isContainerBackground(String path, boolean uIsZero, int w, int h) {
        return uIsZero && w >= 90 && h >= 30 && path.startsWith("textures/gui/container/");
    }
}
