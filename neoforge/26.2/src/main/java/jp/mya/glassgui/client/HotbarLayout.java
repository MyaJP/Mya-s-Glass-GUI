package jp.mya.glassgui.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import jp.mya.glassgui.client.api.ReGlassConfig;
import jp.mya.glassgui.client.settings.Shapes;
import java.util.Set;

/**
 * The HUD hotbar in the proportions of the iOS tab bar: thicker and longer than vanilla's, with its items further
 * apart, and what vanilla draws on top of the hotbar moved up to make room.
 */
public final class HotbarLayout {
    /** Distance between the centres of neighbouring items; vanilla's is 20. */
    public static final int PITCH = 24;
    public static final int BAR_HEIGHT = 24;
    /** From the end of the bar to the first item's place: the resting pill sits 2 px inside the bar all round. */
    public static final int PADDING = 3;
    /**
     * The bar's ends are true half circles, as the pill's are. Just under half the height, because the glass shader
     * eases a radius of exactly half into a continuous capsule.
     */
    public static final float END_RADIUS = BAR_HEIGHT * 0.499f;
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

    /** The flat selection shown at rest. */
    private static final int PILL_ALPHA = 0x45;

    /** The layer being drawn higher, until it is done. */
    private static Identifier raised;

    private HotbarLayout() {}

    /** Draws the resting selection, a white capsule, at the given share of its strength. */
    public static void drawPill(GuiGraphicsExtractor context, float cx, float cy, float halfW, float halfH, float strength) {
        int alpha = Math.round(PILL_ALPHA * strength);
        if (alpha <= 0) {
            return;
        }
        float scale = (float) Minecraft.getInstance().getWindow().getGuiScale();
        context.pose().pushMatrix();
        context.pose().scale(1f / scale, 1f / scale);
        int x0 = Math.round((cx - halfW) * scale);
        int y0 = Math.round((cy - halfH) * scale);
        int width = Math.round((cx + halfW) * scale) - x0;
        int height = Math.round((cy + halfH) * scale) - y0;
        Shapes.round(context, x0, y0, width, height, height * 0.5f, alpha << 24 | 0xFFFFFF);
        context.pose().popMatrix();
    }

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
