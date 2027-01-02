package jp.mya.glassgui.client;

import java.util.Arrays;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import jp.mya.glassgui.client.runtime.PendingPress;
import net.neoforged.neoforge.common.NeoForge;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.Button;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;
import jp.mya.glassgui.client.runtime.PlatformInput;
import jp.mya.glassgui.client.api.ReGlassConfig;
import jp.mya.glassgui.client.api.WidgetStyle;
import jp.mya.glassgui.client.config.ReGlassSettingsIO;
import jp.mya.glassgui.client.screen.config.ReGlassConfigScreen;


public class ReGlassClient {
    private static final KeyMapping.Category KEY_CATEGORY = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("mya_glass_gui", "main"));
    private static final KeyMapping CONFIG_KEY = new KeyMapping("key.mya_glass_gui.config", InputConstants.UNKNOWN.getValue(), KEY_CATEGORY);
    private static final KeyMapping PLAYGROUND_KEY = new KeyMapping("key.mya_glass_gui.playground", InputConstants.UNKNOWN.getValue(), KEY_CATEGORY);
    private static final KeyMapping TOGGLE_REDESIGN_KEY = new KeyMapping("key.mya_glass_gui.toggle_redesign", InputConstants.UNKNOWN.getValue(), KEY_CATEGORY);
    private static boolean toggleRedesignWasDown;

    public static Minecraft minecraftClient;

    public void onInitializeClient() {
        minecraftClient = Minecraft.getInstance();

        ReGlassSettingsIO.loadIntoMemory();

        // Every new press drops a waiting one (its release may never have arrived); the release then runs it.
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Opening opening) ->
                jp.mya.glassgui.client.settings.SidebarSettingsScreen.onScreenOpening(opening));
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (ScreenEvent.MouseButtonPressed.Pre press) -> PendingPress.clear());
        NeoForge.EVENT_BUS.addListener((ScreenEvent.MouseButtonReleased.Post release) ->
                PendingPress.release(release.getScreen(), release.getMouseButtonEvent()));

        // The hotbar is taller than vanilla's, so what sits above it moves up.
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (RenderGuiLayerEvent.Pre layer) -> HotbarLayout.beforeLayer(layer));
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (RenderGuiLayerEvent.Post layer) -> HotbarLayout.afterLayer(layer));

        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post tickEvent) -> {
            Minecraft client = Minecraft.getInstance();
            handleGlobalToggleRedesignKey(client);
            while (CONFIG_KEY.consumeClick()) {
                if (client.gui.screen() == null) {
                    client.gui.setScreen(new ReGlassConfigScreen(null));
                }
            }
            while (PLAYGROUND_KEY.consumeClick()) {
                if (client.gui.screen() == null) {
                    client.gui.setScreen(new PlaygroundScreen());
                }
            }
        });
    }

    public static KeyMapping[] appendKeyMappings(KeyMapping[] existingMappings) {
        KeyMapping[] mappings = Arrays.copyOf(existingMappings, existingMappings.length + 3);
        mappings[existingMappings.length] = CONFIG_KEY;
        mappings[existingMappings.length + 1] = PLAYGROUND_KEY;
        mappings[existingMappings.length + 2] = TOGGLE_REDESIGN_KEY;
        return mappings;
    }

    private static void handleGlobalToggleRedesignKey(Minecraft client) {
        boolean down = isGlobalKeyDown(client, TOGGLE_REDESIGN_KEY);
        if (down && !toggleRedesignWasDown) {
            ReGlassConfig.INSTANCE.features.enableRedesign = !ReGlassConfig.INSTANCE.features.enableRedesign;
            ReGlassSettingsIO.saveFromMemory();
        }
        toggleRedesignWasDown = down;
    }

    private static boolean isGlobalKeyDown(Minecraft client, KeyMapping keyMapping) {
        if (keyMapping.isUnbound()) {
            return false;
        }
        InputConstants.Key key = InputConstants.getKey(keyMapping.saveString());
        if (key.getType() == InputConstants.Type.MOUSE) {
            return PlatformInput.isMouseButtonDown(key.getValue());
        }
        return InputConstants.isKeyDown(client.getWindow(), key.getValue());
    }

    public static class PlaygroundScreen extends Screen {
        private boolean blur;

        public PlaygroundScreen() {
            super(Component.literal("ReGlass Playground"));
        }

        @Override
        protected void init() {
            super.init();

            WidgetStyle customStyle = WidgetStyle.create().tint(0xFFAA00, 0.4f).blurRadius(0).shadow(25f, 0.2f, 0f, 3f).smoothing(.05f).shadowColor(0x000000, 1.0f);
            addRenderableWidget(new LiquidGlassWidget(width / 2 - 75, height / 2 - 25, 150, 50, customStyle).setMoveable(true));
        }

        @Override
        public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
            context.text(minecraftClient.font, Component.literal("This is a Minecraft Screen"), width / 2 - 70, 10, 0xFFFFFFFF, true);
            super.extractRenderState(context, mouseX, mouseY, delta);
        }

        @Override
        public void extractBackground(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
            if (blur) super.extractBackground(context, mouseX, mouseY, delta);
        }

        @Override
        public boolean mouseClicked(MouseButtonEvent click, boolean isDouble) {
            if (click.button() == PlatformInput.RIGHT_MOUSE_BUTTON) {
                addRenderableWidget(new LiquidGlassWidget((int) click.x() - 50, (int) click.y() - 50, 100, 100, WidgetStyle.create().smoothing(.05f))).setMoveable(true);
                return true;
            }
            return super.mouseClicked(click, isDouble);
        }
    }
}

