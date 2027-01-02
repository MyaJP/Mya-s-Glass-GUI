package jp.mya.glassgui.client;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import jp.mya.glassgui.client.api.ReGlassConfig;
import java.util.Set;

/**
 * The HUD hotbar in the proportions of the iOS tab bar: thicker and longer than vanilla's, with its items further
 * apart, and what vanilla draws on top of the hotbar moved up to make room.
 */
public final class HotbarLayout {
    /** Distance between the centres of neighbouring items; vanilla's is 20. */
    public static final int PITCH = 24;
    public static final int BAR_HEIGHT = 24;
    /** From the end of the bar to the first item's place. */
    public static final int PADDING = 4;
    public static final int WIDTH = 9 * PITCH + 2 * PADDING;
    /** Half size of the selection lens: a capsule a little taller than the bar, as on iOS. */
    public static final int LENS_HALF_WIDTH = 15;
    public static final int LENS_HALF_HEIGHT = 13;
    /** How far what sits above the hotbar moves up. */
    private static final int RAISE = 4;

    private static final Set<Identifier> ABOVE = Set.of(
            VanillaGuiLayers.PLAYER_HEALTH, VanillaGuiLayers.ARMOR_LEVEL, VanillaGuiLayers.FOOD_LEVEL,
            VanillaGuiLayers.VEHICLE_HEALTH, VanillaGuiLayers.AIR_LEVEL,
            VanillaGuiLayers.CONTEXTUAL_INFO_BAR_BACKGROUND, VanillaGuiLayers.EXPERIENCE_LEVEL,
            VanillaGuiLayers.CONTEXTUAL_INFO_BAR, VanillaGuiLayers.SELECTED_ITEM_NAME,
            VanillaGuiLayers.OVERLAY_MESSAGE);

    /** The layer being drawn higher, until it is done. */
    private static Identifier raised;

    private HotbarLayout() {}

    /** Whether the glass hotbar takes the place of vanilla's. */
    private static boolean active() {
        Minecraft mc = Minecraft.getInstance();
        return ReGlassConfig.INSTANCE.features.enableRedesign && ReGlassConfig.INSTANCE.features.hotbar
                && (mc.gameMode == null || !mc.gameMode.isSpectator());
    }

    public static void beforeLayer(RenderGuiLayerEvent.Pre event) {
        if (ABOVE.contains(event.getName()) && active()) {
            raised = event.getName();
            event.getGuiGraphics().pose().pushMatrix();
            event.getGuiGraphics().pose().translate(0f, -RAISE);
        }
    }

    public static void afterLayer(RenderGuiLayerEvent.Post event) {
        if (event.getName().equals(raised)) {
            raised = null;
            event.getGuiGraphics().pose().popMatrix();
        }
    }
}
