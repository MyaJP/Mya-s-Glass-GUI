package jp.mya.glassgui.client.runtime;

import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;

/**
 * The button press waiting for its release, so that buttons act on release. The release is taken from the screen event
 * itself: not every container forwards mouseReleased to the child that was pressed.
 */
public final class PendingPress {
    private static AbstractWidget widget;
    private static Screen screen;
    private static int button;
    private static Consumer<MouseButtonEvent> action;

    private PendingPress() {}

    public static void start(AbstractWidget pressed, int mouseButton, Consumer<MouseButtonEvent> onRelease) {
        widget = pressed;
        screen = Minecraft.getInstance().gui.screen();
        button = mouseButton;
        action = onRelease;
    }

    public static void clear() {
        widget = null;
        screen = null;
        action = null;
    }

    public static boolean isFor(AbstractWidget candidate) {
        return widget == candidate && screen == Minecraft.getInstance().gui.screen();
    }

    /** Runs the pressed button if the mouse is still on it; dragging off it before letting go cancels. */
    public static void release(Screen releasedOn, MouseButtonEvent release) {
        if (widget == null || release.button() != button) {
            return;
        }
        AbstractWidget pressed = widget;
        Screen pressedScreen = screen;
        Consumer<MouseButtonEvent> run = action;
        clear();
        if (pressedScreen == releasedOn && pressed.active && pressed.visible && pressed.isMouseOver(release.x(), release.y())) {
            run.accept(release);
        }
    }
}
