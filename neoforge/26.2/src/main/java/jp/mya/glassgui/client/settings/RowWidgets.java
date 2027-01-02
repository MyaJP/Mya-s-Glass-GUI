package jp.mya.glassgui.client.settings;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.client.gui.components.AbstractWidget;

/**
 * Vanilla option widgets that the sidebar settings screen shows as rows. They keep handling the mouse, the keyboard and
 * their tooltips; only their own drawing is left out (see the slider and button mixins).
 */
public final class RowWidgets {
    private static final Set<AbstractWidget> WIDGETS = Collections.newSetFromMap(new WeakHashMap<>());

    private RowWidgets() {}

    static void add(AbstractWidget widget) {
        WIDGETS.add(widget);
    }

    public static boolean contains(Object widget) {
        return WIDGETS.contains(widget);
    }
}
