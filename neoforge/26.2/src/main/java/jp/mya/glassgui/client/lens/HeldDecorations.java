package jp.mya.glassgui.client.lens;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Stack counts, durability bars and cooldowns held back so that they are drawn over the lens and stay readable. */
public final class HeldDecorations {
    private static List<Consumer<GuiGraphicsExtractor>> held;

    private HeldDecorations() {}

    /** From now until {@link #take()}, item decorations are collected instead of drawn. */
    public static void start() {
        held = new ArrayList<>();
    }

    public static boolean holding() {
        return held != null;
    }

    public static void add(Consumer<GuiGraphicsExtractor> decoration) {
        held.add(decoration);
    }

    /** Stops holding and hands back what was collected. */
    public static List<Consumer<GuiGraphicsExtractor>> take() {
        List<Consumer<GuiGraphicsExtractor>> taken = held;
        held = null;
        return taken;
    }
}
