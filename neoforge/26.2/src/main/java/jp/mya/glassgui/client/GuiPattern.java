package jp.mya.glassgui.client;

import jp.mya.glassgui.client.api.ReGlassConfig;
import jp.mya.glassgui.client.api.WidgetStyle;

/** The selectable GUI designs, and the surface styles each of them uses. */
public final class GuiPattern {
    /** Corner radius of a Pattern 3 panel: concentric with the 6px wells inside its 5px padding. */
    public static final float ACCENT_PANEL_RADIUS = 11f;

    // Pattern 3 follows iOS light mode: these are its label colours.
    /** iOS "label": primary text. */
    public static final int INK = 0xFF000000;
    /** iOS "secondaryLabel" as it looks on white. */
    public static final int INK_SECONDARY = 0xFF8A8A8E;

    private GuiPattern() {
    }

    public static int labelColor() {
        return accent() ? INK : 0xFFFFFFFF;
    }

    public static boolean labelShadow() {
        return !accent();
    }

    public static int current() {
        return ReGlassConfig.INSTANCE.guiPattern;
    }

    /** Pattern 1: every slot group is its own glass plate. */
    public static boolean plates() {
        return current() == 1;
    }

    /** Pattern 3: flat panels, glass only where the player is interacting. */
    public static boolean accent() {
        return current() == 3;
    }

    public static float panelRadius() {
        return accent() ? ACCENT_PANEL_RADIUS : 6f;
    }

    /** The surface behind a whole panel (Patterns 2 and 3). */
    public static WidgetStyle panel() {
        WidgetStyle style = WidgetStyle.create().layer(1);
        return accent() ? style.matte().blurRadius(20).smoothing(0f) : style;
    }

    /** A flat recessed area on a panel (Patterns 2 and 3). */
    public static WidgetStyle well() {
        WidgetStyle style = WidgetStyle.create().layer(2).smoothing(0f).shadowColor(0x000000, 0f);
        return accent() ? style.lightWell() : style.well();
    }

    /** A recessed area where Pattern 1 draws its own glass instead. */
    public static WidgetStyle inset(WidgetStyle pattern1Glass) {
        return plates() ? pattern1Glass : well();
    }

    /** A text field: Pattern 1's glass, a dark well, or iOS's light grey fill. */
    public static WidgetStyle field(WidgetStyle pattern1Glass) {
        return accent() ? well().fill() : inset(pattern1Glass);
    }

    /** A tab that is not selected: glass in Patterns 1 and 2, flat in Pattern 3. */
    public static WidgetStyle tab(boolean selected, WidgetStyle glass) {
        return accent() && !selected ? glass.matte().blurRadius(20).smoothing(0f) : glass;
    }
}
