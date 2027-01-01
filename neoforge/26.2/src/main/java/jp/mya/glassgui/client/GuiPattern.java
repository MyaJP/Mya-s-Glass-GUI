package jp.mya.glassgui.client;

import jp.mya.glassgui.client.api.ReGlassConfig;
import jp.mya.glassgui.client.api.WidgetStyle;

/** The selectable GUI designs: 1 = a glass plate per slot group, 2 = one big glass plate with flat slot wells. */
public final class GuiPattern {
    private GuiPattern() {
    }

    /** Pattern 1: every slot group is its own glass plate. */
    public static boolean plates() {
        return ReGlassConfig.INSTANCE.guiPattern == 1;
    }

    /** A recessed area: a dark well in Pattern 2, Pattern 1's own glass in Pattern 1. */
    public static WidgetStyle inset(WidgetStyle pattern1Glass) {
        return plates() ? pattern1Glass : WidgetStyle.create().well().layer(2).smoothing(0f).shadowColor(0x000000, 0f);
    }
}
