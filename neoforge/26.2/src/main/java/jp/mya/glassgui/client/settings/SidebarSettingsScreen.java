package jp.mya.glassgui.client.settings;

import com.mojang.blaze3d.platform.cursor.CursorTypes;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractStringWidget;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.AccessibilityOptionsScreen;
import net.minecraft.client.gui.screens.options.ChatOptionsScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.gui.screens.options.SkinCustomizationScreen;
import net.minecraft.client.gui.screens.options.SoundOptionsScreen;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import net.minecraft.client.gui.screens.options.controls.ControlsScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.lwjgl.glfw.GLFW;
import jp.mya.glassgui.client.api.ReGlassApi;
import jp.mya.glassgui.client.api.ReGlassConfig;
import jp.mya.glassgui.client.api.WidgetStyle;
import jp.mya.glassgui.client.lens.LensStrata;
import jp.mya.glassgui.client.lens.SlotLens;
import jp.mya.glassgui.client.lens.SlotLensPass;
import jp.mya.glassgui.mixin.accessor.DrawContextAccessor;
import jp.mya.glassgui.mixin.accessor.OptionsScreenAccessor;
import jp.mya.glassgui.mixin.accessor.OptionsSubScreenAccessor;
import jp.mya.glassgui.mixin.accessor.SliderWidgetAccessor;

/**
 * The options screen as a sidebar with a content pane, like the Settings app of iPadOS and macOS: both panes are glass.
 *
 * <p>The rows are the widgets of the vanilla option screens, which are built but never opened. So vanilla (and any mod
 * that adds options to those screens) still decides what is listed and how a value is changed and saved; this screen only
 * places the widgets and draws them as rows. It extends {@link OptionsSubScreen} because vanilla refreshes dependent
 * options (the graphics preset, for one) on the current screen only if it is one.
 */
public class SidebarSettingsScreen extends OptionsSubScreen {

    private enum Category {
        GAME("game", "gear"),
        VIDEO("video", "video"),
        SOUND("sound", "sound"),
        CONTROLS("controls", "keys"),
        LANGUAGE("language", "globe"),
        CHAT("chat", "chat"),
        SKIN("skin", "skin"),
        PACKS("packs", "pack"),
        ACCESSIBILITY("accessibility", "access"),
        OTHER("other", "info");

        final Component title;
        final Identifier icon;

        Category(String key, String icon) {
            this.title = Component.translatable("mya_glass_gui.settings." + key);
            this.icon = texture(icon);
        }
    }

    private enum Kind { HEADER, SLIDER, SWITCH, VALUE, ACTION, PLAIN }

    private static final class Row {
        final Kind kind;
        final AbstractWidget widget;
        /** Replaces the widget's own label. */
        final Component label;
        final boolean visible;
        int top;
        int height;

        Row(Kind kind, AbstractWidget widget, Component label) {
            this.kind = kind;
            this.widget = widget;
            this.label = label;
            this.visible = widget.visible;
        }
    }

    private static final Identifier CHECK = texture("check");
    private static final Identifier CHEVRON = texture("chevron");
    private static final int ICON_TEXTURE = 72;

    private static final int BLUE = 0xFF3291FF;
    /** The same style as the inventory plate: the shader turns this dark tint into a 10% white veil. */
    private static final int PANEL_TINT = 0x000000;
    private static final int GREEN = 0xFF34C759;
    private static final int WHITE = 0xFFFFFFFF;

    private static final int SLIDER_ROW = 46;
    private static final int PLAIN_ROW = 40;
    private static final int HEADER_ROW = 24;

    private static SidebarSettingsScreen current;
    /** The vanilla screen opened from "classic options": it must stay as it is. */
    private static Screen classic;
    private static Category lastCategory = Category.GAME;

    private final boolean inWorld;
    private Category category = lastCategory;

    private final Map<Category, OptionsSubScreen> sources = new EnumMap<>(Category.class);
    private OptionsScreen hub;
    /** Vanilla screens built here: a screen opened from a row returns to one of them, which has to lead back here. */
    private final Set<Screen> owned = new HashSet<>();

    private final List<Row> rows = new ArrayList<>();
    private int contentHeight;
    private float scroll;
    private boolean restartShown;
    private AbstractSliderButton pressedSlider;
    /** The done button or sidebar item being held: like the other buttons, they act on release. */
    private boolean donePressed;
    private Category pressedCategory;

    private int left, top, panelHeight, sideWidth, contentX, contentWidth, viewTop, viewBottom;
    private float itemPitch;
    /** Framebuffer pixels per GUI pixel. */
    private float scale;

    public SidebarSettingsScreen(Screen lastScreen, boolean inWorld) {
        super(lastScreen, net.minecraft.client.Minecraft.getInstance().options,
                Component.translatable("mya_glass_gui.settings.title"));
        this.inWorld = inWorld;
    }

    /** Opens this screen instead of the vanilla options screen, and leads back here from the screens it opened. */
    public static void onScreenOpening(ScreenEvent.Opening event) {
        Screen next = event.getNewScreen();
        if (next == null) {
            return;
        }
        if (current != null && current.owned.contains(next)) {
            event.setNewScreen(current);
            return;
        }
        if (next.getClass() == OptionsScreen.class && next != classic && ReGlassConfig.INSTANCE.features.enableRedesign) {
            OptionsScreenAccessor vanilla = (OptionsScreenAccessor) next;
            event.setNewScreen(new SidebarSettingsScreen(vanilla.mya_glass_gui$lastScreen(), vanilla.mya_glass_gui$inWorld()));
        }
    }

    private static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath("mya_glass_gui", "textures/gui/settings/" + name + ".png");
    }

    // ---- Building -------------------------------------------------------------------------------------------------

    @Override
    protected void init() {
        current = this;
        layoutPanels();
        buildRows();
    }

    @Override
    protected void addOptions() {
    }

    @Override
    protected void repositionElements() {
        rebuildWidgets();
    }

    private void layoutPanels() {
        int margin = Math.max(4, Math.round(height * 0.03f));
        int totalWidth = Math.min(width - 2 * margin, 618);
        panelHeight = Math.min(height - 2 * margin, 400);
        left = (width - totalWidth) / 2;
        top = (height - panelHeight) / 2;
        sideWidth = Math.clamp(Math.round(totalWidth * 0.27f), 104, 167);
        contentX = left + sideWidth + 11;
        contentWidth = totalWidth - sideWidth - 11;
        itemPitch = Math.min(28.7f, (panelHeight - 52) / (float) Category.values().length);
        viewTop = top + 42;
        viewBottom = top + panelHeight - 8;
    }

    private void buildRows() {
        rows.clear();
        pressedSlider = null;
        restartShown = false;
        switch (category) {
            case GAME -> {
                for (AbstractWidget widget : hubWidgets()) {
                    String key = key(widget);
                    if (widget instanceof AbstractSliderButton || key.equals("options.worldOptions.button")
                            || key.equals("options.online")) {
                        addRow(widget, null);
                    }
                }
            }
            case VIDEO -> {
                if (ModList.get().isLoaded("sodium")) {
                    addHubRow("options.video", Component.translatable("mya_glass_gui.settings.sodium"));
                }
                if (options.isRestartRequiredToApplyVideoSettings()) {
                    restartShown = true;
                    rows.add(new Row(Kind.HEADER, Button.builder(Component.translatable("options.restartRequired"), b -> {}).build(), null));
                }
                addSourceRows();
            }
            case LANGUAGE -> addHubRow("options.language", Component.translatable("mya_glass_gui.settings.choose_language"));
            case PACKS -> addHubRow("options.resourcepack", Component.translatable("mya_glass_gui.settings.choose_packs"));
            case OTHER -> {
                for (AbstractWidget widget : hubWidgets()) {
                    String key = key(widget);
                    boolean elsewhere = widget instanceof AbstractSliderButton || switch (key) {
                        case "options.worldOptions.button", "options.online", "options.skinCustomisation", "options.sounds",
                             "options.video", "options.controls", "options.language", "options.chat", "options.resourcepack",
                             "options.accessibility", "gui.done" -> true;
                        default -> false;
                    };
                    if (!elsewhere) {
                        addRow(widget, null);
                    }
                }
                addRow(Button.builder(Component.translatable("mya_glass_gui.settings.classic"), button -> {
                    classic = new OptionsScreen(this, options, inWorld);
                    minecraft.gui.setScreen(classic);
                }).build(), null);
            }
            default -> addSourceRows();
        }

        int y = 0;
        for (Row row : rows) {
            row.top = y;
            row.height = switch (row.kind) {
                case HEADER -> HEADER_ROW;
                case SLIDER -> SLIDER_ROW;
                default -> PLAIN_ROW;
            };
            y += row.height;
        }
        contentHeight = y;
        scroll = Math.clamp(scroll, 0f, maxScroll());
        placeWidgets();
    }

    private void addRow(AbstractWidget widget, Component label) {
        Kind kind;
        if (widget instanceof AbstractStringWidget) {
            kind = Kind.HEADER;
        } else if (widget instanceof AbstractSliderButton) {
            kind = Kind.SLIDER;
        } else if (widget instanceof CycleButton<?> cycle) {
            kind = cycle.getValue() instanceof Boolean ? Kind.SWITCH : Kind.VALUE;
        } else if (widget instanceof AbstractButton) {
            kind = Kind.ACTION;
        } else {
            kind = Kind.PLAIN;
        }
        rows.add(new Row(kind, widget, label));
        if (kind != Kind.HEADER) {
            if (kind != Kind.PLAIN) {
                RowWidgets.add(widget);
            }
            addWidget(widget);
        }
    }

    private void addHubRow(String key, Component label) {
        for (AbstractWidget widget : hubWidgets()) {
            if (key(widget).equals(key)) {
                addRow(widget, label);
                return;
            }
        }
    }

    /** The widgets of the vanilla options screen: field of view, world or online options and the links. */
    private List<AbstractWidget> hubWidgets() {
        if (hub == null) {
            hub = new OptionsScreen(this, options, inWorld);
            owned.add(hub);
        }
        hub.init(width, height);
        List<AbstractWidget> widgets = new ArrayList<>();
        for (GuiEventListener child : hub.children()) {
            if (child instanceof AbstractWidget widget && !(widget instanceof AbstractStringWidget)) {
                widgets.add(widget);
            }
        }
        return widgets;
    }

    private void addSourceRows() {
        OptionsSubScreen source = sources.get(category);
        if (source == null) {
            source = switch (category) {
                case VIDEO -> new VideoSettingsScreen(this, minecraft, options);
                case SOUND -> new SoundOptionsScreen(this, options);
                case CONTROLS -> new ControlsScreen(this, options);
                case CHAT -> new ChatOptionsScreen(this, options);
                case SKIN -> new SkinCustomizationScreen(this, options);
                case ACCESSIBILITY -> new AccessibilityOptionsScreen(this, options);
                default -> throw new IllegalStateException(category.name());
            };
            sources.put(category, source);
            owned.add(source);
        }
        source.init(width, height);

        OptionsList list = ((OptionsSubScreenAccessor) source).mya_glass_gui$list();
        if (list != null) {
            for (Object entry : list.children()) {
                if (entry instanceof ContainerEventHandler handler) {
                    for (GuiEventListener child : handler.children()) {
                        if (child instanceof AbstractWidget widget) {
                            addRow(widget, null);
                        }
                    }
                }
            }
        }
        // Buttons outside the list, such as the link to the accessibility guide.
        for (GuiEventListener child : source.children()) {
            if (child instanceof AbstractButton button && !key(button).equals("gui.done")) {
                addRow(button, null);
            }
        }
    }

    private static String key(AbstractWidget widget) {
        return widget.getMessage().getContents() instanceof TranslatableContents contents ? contents.getKey() : "";
    }

    // ---- Leaving --------------------------------------------------------------------------------------------------

    /** What the vanilla screen does when it is closed: apply what waits for that, then save. */
    private void close(OptionsSubScreen source) {
        OptionsList list = ((OptionsSubScreenAccessor) source).mya_glass_gui$list();
        if (list != null) {
            list.applyUnsavedChanges();
        }
        if (source instanceof VideoSettingsScreen) {
            minecraft.getWindow().changeFullscreenVideoMode();
        }
        source.removed();
    }

    @Override
    public void removed() {
        pressedSlider = null;
        donePressed = false;
        pressedCategory = null;
        for (OptionsSubScreen source : List.copyOf(sources.values())) {
            close(source);
        }
        sources.clear();
        hub = null;
        super.removed();
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(lastScreen);
    }

    @Override
    public void tick() {
        OptionsSubScreen source = sources.get(category);
        if (source != null) {
            source.tick();
        }
        if (category == Category.VIDEO && restartShown != options.isRestartRequiredToApplyVideoSettings()) {
            rebuildWidgets();
        }
    }

    @Override
    public void resetOption(OptionInstance<?> option) {
        for (OptionsSubScreen source : sources.values()) {
            source.resetOption(option);
        }
    }

    private void select(Category next) {
        if (next == category) {
            return;
        }
        OptionsSubScreen source = sources.remove(category);
        if (source != null) {
            close(source);
        }
        category = next;
        lastCategory = next;
        scroll = 0f;
        rebuildWidgets();
    }

    // ---- Input ----------------------------------------------------------------------------------------------------

    private float maxScroll() {
        return Math.max(0, contentHeight - (viewBottom - viewTop));
    }

    private boolean onDone(double x, double y) {
        return Math.hypot(x - (contentX + contentWidth - 24), y - (top + 22)) <= 15;
    }

    private Category categoryAt(double x, double y) {
        if (x < left || x >= left + sideWidth) {
            return null;
        }
        Category[] all = Category.values();
        for (int i = 0; i < all.length; i++) {
            if (Math.abs(y - itemCentre(i)) < itemPitch / 2f) {
                return all[i];
            }
        }
        return null;
    }

    private float itemCentre(int index) {
        return top + 20f + itemPitch * 0.5f + 16f + index * itemPitch;
    }

    private boolean inView(double x, double y) {
        return x >= contentX && x < contentX + contentWidth && y >= viewTop && y < viewBottom;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent click, boolean isDouble) {
        donePressed = false;
        pressedCategory = null;
        if (click.button() == 0) {
            donePressed = onDone(click.x(), click.y());
            pressedCategory = categoryAt(click.x(), click.y());
            if (donePressed || pressedCategory != null) {
                return true;
            }
        }
        // Rows scrolled out above or below must not be clickable there.
        if (!inView(click.x(), click.y())) {
            return false;
        }
        boolean handled = super.mouseClicked(click, isDouble);
        if (handled && getFocused() instanceof AbstractSliderButton slider && slider.isMouseOver(click.x(), click.y())) {
            pressedSlider = slider;
        }
        return handled;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent release) {
        pressedSlider = null;
        if (release.button() == 0 && (donePressed || pressedCategory != null)) {
            // Letting go somewhere else cancels.
            boolean done = donePressed && onDone(release.x(), release.y());
            Category hit = categoryAt(release.x(), release.y()) == pressedCategory ? pressedCategory : null;
            donePressed = false;
            pressedCategory = null;
            if (done || hit != null) {
                AbstractWidget.playButtonClickSound(minecraft.getSoundManager());
                if (done) {
                    onClose();
                } else {
                    select(hit);
                }
            }
            return true;
        }
        return super.mouseReleased(release);
    }

    // The wheel only scrolls: vanilla would also step the value of a cycle button under the cursor.
    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        scroll = Math.clamp(scroll - (float) vertical * 24f, 0f, maxScroll());
        placeWidgets();
        return true;
    }

    /** Puts each row's widget where the row is; the widget decides what a click there does. */
    private void placeWidgets() {
        int rowLeft = contentX + 19;
        int rowRight = contentX + contentWidth - 19;
        for (Row row : rows) {
            AbstractWidget widget = row.widget;
            int y = rowY(row);
            if (row.kind == Kind.HEADER) {
                continue;
            }
            switch (row.kind) {
                case SLIDER -> {
                    // Vanilla maps the mouse to the value over [x + 4, x + width - 4]: the travel of the knob.
                    widget.setX(rowLeft + 7);
                    widget.setWidth(rowRight - rowLeft - 13);
                    widget.setY(y + 22);
                    widget.setHeight(18);
                }
                case SWITCH -> {
                    widget.setX(rowRight - 34);
                    widget.setWidth(36);
                    widget.setY(y + (row.height - 24) / 2);
                    widget.setHeight(24);
                }
                default -> {
                    widget.setX(contentX + 8);
                    widget.setWidth(contentWidth - 16);
                    widget.setY(y + 2);
                    widget.setHeight(row.kind == Kind.PLAIN ? 20 : row.height - 4);
                }
            }
            widget.visible = row.visible && y + row.height > viewTop && y < viewBottom;
        }
    }

    private int rowY(Row row) {
        return Math.round(viewTop + row.top - scroll);
    }

    // ---- Drawing --------------------------------------------------------------------------------------------------

    @Override
    public void extractBackground(GuiGraphicsExtractor context, int mouseX, int mouseY, float partialTick) {
        if (minecraft.level == null) {
            extractPanorama(context, partialTick);
        } else {
            minecraft.gui.hud.extractDeferredSubtitles();
        }
        context.fill(0, 0, width, height, 0x33000000);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float partialTick) {
        scale = minecraft.getWindow().getGuiScale();
        placeWidgets();

        glass(context, left, top, sideWidth, panelHeight, 19f, PANEL_TINT, 0.16f, 12, 0f);
        glass(context, contentX, top, contentWidth, panelHeight, 19f, PANEL_TINT, 0.16f, 12, 0f);
        // The done button is the prominent one, filled with blue. Held, it looks pressed like the other buttons.
        float held = donePressed && onDone(mouseX, mouseY) ? 1f : 0f;
        glass(context, contentX + contentWidth - 39, top + 7, 30, 30, 15f, BLUE & 0xFFFFFF, 1f, 13, held);

        drawSidebar(context, mouseX, mouseY);

        float titleSize = (scale + 1f) / scale;
        text(context, category.title.getString(), contentX + 19, top + 22 - 4 * titleSize, titleSize, WHITE);
        image(context, CHECK, contentX + contentWidth - 24, top + 22, 14f, WHITE);
        if (onDone(mouseX, mouseY)) {
            context.requestCursor(CursorTypes.POINTING_HAND);
        }

        context.enableScissor(contentX + 1, viewTop, contentX + contentWidth - 1, viewBottom);
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            int y = rowY(row);
            if (!row.visible || y + row.height <= viewTop || y >= viewBottom) {
                continue;
            }
            if (row.kind != Kind.HEADER) {
                // Draws nothing for row widgets; keeps hover, tooltips and delayed slider values working.
                row.widget.extractRenderState(context, mouseX, mouseY, partialTick);
            }
            boolean separator = row.kind != Kind.HEADER && i + 1 < rows.size() && rows.get(i + 1).kind != Kind.HEADER;
            drawRow(context, row, y, separator);
        }
        context.disableScissor();

        drawScrollbar(context);
        drawSliderLens(context);
        super.extractRenderState(context, mouseX, mouseY, partialTick);
    }

    private void glass(GuiGraphicsExtractor context, int x, int y, int w, int h, float radius, int tint, float alpha,
            int layer, float held) {
        ReGlassApi.create(context)
                .dimensions(x, y, w, h)
                .cornerRadius(radius)
                .hover(held)
                .focus(held)
                .style(WidgetStyle.create().tint(tint, alpha).layer(layer))
                .render();
    }

    private void drawSidebar(GuiGraphicsExtractor context, int mouseX, int mouseY) {
        float titleSize = (scale + 1f) / scale;
        text(context, this.title.getString(), left + 13, top + 20 - 4 * titleSize, titleSize, WHITE);
        Category[] all = Category.values();
        Category hovered = categoryAt(mouseX, mouseY);
        float pill = Math.min(27f, itemPitch - 1.5f);
        float icon = Math.min(18.7f, itemPitch - 7f);
        for (int i = 0; i < all.length; i++) {
            float cy = itemCentre(i);
            if (all[i] == category || all[i] == hovered) {
                shape(context, left + 7, cy - pill / 2f, sideWidth - 14, pill, pill / 2f,
                        all[i] == category ? 0x52FFFFFF : 0x22FFFFFF, false);
            }
            image(context, all[i].icon, left + 22, cy, icon, WHITE, ICON_TEXTURE);
            text(context, fit(all[i].title.getString(), sideWidth - 43), left + 37, cy - 4, 1f, WHITE);
        }
        if (hovered != null) {
            context.requestCursor(CursorTypes.POINTING_HAND);
        }
    }

    private void drawRow(GuiGraphicsExtractor context, Row row, int y, boolean separator) {
        AbstractWidget widget = row.widget;
        float rowLeft = contentX + 19;
        float rowRight = contentX + contentWidth - 19;

        if (row.kind == Kind.HEADER) {
            text(context, fit(widget.getMessage().getString(), (int) (rowRight - rowLeft)), rowLeft, y + row.height - 12, 1f, 0xB3FFFFFF);
            return;
        }
        if (row.kind == Kind.PLAIN) {
            return;
        }

        String label = widget.getMessage().getString();
        String value = "";
        if (row.label != null) {
            label = row.label.getString();
        } else if (row.kind != Kind.ACTION) {
            for (String mark : new String[] {": ", "："}) {
                int at = label.indexOf(mark);
                if (at > 0) {
                    value = label.substring(at + mark.length());
                    label = label.substring(0, at);
                    break;
                }
            }
        }
        if (row.kind == Kind.ACTION) {
            label = label.replaceAll("(\\.\\.\\.|…)$", "");
        }

        float fade = widget.active ? 1f : 0.4f;
        int ink = faded(WHITE, fade);
        float middle = y + row.height / 2f;

        if ((row.kind == Kind.VALUE || row.kind == Kind.ACTION) && widget.isHovered() && widget.active) {
            shape(context, contentX + 8, y + 2, contentWidth - 16, row.height - 4, 10f, 0x1EFFFFFF, true);
        }

        switch (row.kind) {
            case SLIDER -> {
                int valueWidth = font.width(value);
                text(context, fit(label, (int) (rowRight - rowLeft) - valueWidth - 12), rowLeft, y + 8, 1f, ink);
                text(context, value, rowRight - valueWidth, y + 8, 1f, ink);
                float t = (float) ((SliderWidgetAccessor) widget).getValue();
                float knob = widget.getX() + 4 + t * (widget.getWidth() - 8);
                float cy = widget.getY() + widget.getHeight() / 2f;
                shape(context, rowLeft, cy - 2.33f, rowRight - rowLeft, 4.67f, 2.33f, faded(0x5FFFFFFF, fade), false);
                shape(context, rowLeft, cy - 2.33f, knob - rowLeft, 4.67f, 2.33f, faded(BLUE, fade), false);
                if (widget != pressedSlider) {
                    shape(context, knob - 10.67f, cy - 4.7f, 21.33f, 12f, 6f, faded(0x37000000, fade), false);
                    shape(context, knob - 10.67f, cy - 6f, 21.33f, 12f, 6f, faded(WHITE, fade), false);
                }
            }
            case SWITCH -> {
                boolean on = ((CycleButton<?>) widget).getValue() == Boolean.TRUE;
                text(context, fit(label, (int) (rowRight - rowLeft) - 42), rowLeft, middle - 4, 1f, ink);
                float x = rowRight - 30.67f;
                shape(context, x, middle - 8f, 30.67f, 16f, 8f, faded(on ? GREEN : 0x50FFFFFF, fade), false);
                shape(context, on ? x + 12f : x + 1.33f, middle - 6.67f, 17.33f, 13.33f, 6.67f, faded(WHITE, fade), false);
            }
            case VALUE -> {
                String shown = fit(value, (int) ((rowRight - rowLeft) * 0.55f));
                int valueWidth = font.width(shown);
                text(context, fit(label, (int) (rowRight - rowLeft) - valueWidth - 24), rowLeft, middle - 4, 1f, ink);
                text(context, shown, rowRight - 12 - valueWidth, middle - 4, 1f, ink);
                image(context, CHEVRON, rowRight - 3, middle, 9f, faded(0xAAFFFFFF, fade));
            }
            default -> {
                text(context, fit(label, (int) (rowRight - rowLeft) - 16), rowLeft, middle - 4, 1f, ink);
                image(context, CHEVRON, rowRight - 3, middle, 9f, faded(0xAAFFFFFF, fade));
            }
        }

        if (separator) {
            pixels(context);
            context.fill(px(rowLeft), px(y + row.height) - Math.max(1, Math.round(0.93f * scale)), px(rowRight), px(y + row.height),
                    0x46FFFFFF);
            context.pose().popMatrix();
        }
    }

    private void drawScrollbar(GuiGraphicsExtractor context) {
        float max = maxScroll();
        if (max <= 0f) {
            return;
        }
        float view = viewBottom - viewTop;
        float length = Math.max(20f, view * view / contentHeight);
        shape(context, contentX + contentWidth - 7, viewTop + (view - length) * scroll / max, 3f, length, 1.5f, 0x55FFFFFF, false);
    }

    /** While a slider is held its knob lifts into a clear glass lens, as on iOS. */
    private void drawSliderLens(GuiGraphicsExtractor context) {
        if (pressedSlider == null) {
            return;
        }
        if (GLFW.glfwGetMouseButton(minecraft.getWindow().handle(), 0) != GLFW.GLFW_PRESS) {
            pressedSlider = null;
            return;
        }
        float t = (float) ((SliderWidgetAccessor) pressedSlider).getValue();
        float cy = pressedSlider.getY() + pressedSlider.getHeight() / 2f;
        if (!pressedSlider.visible || cy < viewTop || cy > viewBottom) {
            return;
        }
        SlotLens lens = SlotLens.knob();
        lens.pin(pressedSlider.getX() + 4 + t * (pressedSlider.getWidth() - 8), cy);
        SlotLensPass.active = lens;
        ((LensStrata) ((DrawContextAccessor) context).getGuiRenderState()).mya_glass_gui$lensBeforeNextStratum();
    }

    // ---- Small helpers --------------------------------------------------------------------------------------------

    private String fit(String text, int width) {
        if (font.width(text) <= width) {
            return text;
        }
        return font.plainSubstrByWidth(text, Math.max(0, width - font.width("…"))) + "…";
    }

    private static int faded(int argb, float fade) {
        return Math.round((argb >>> 24) * fade) << 24 | (argb & 0xFFFFFF);
    }

    private int px(float gui) {
        return Math.round(gui * scale);
    }

    /** Switches the pose to framebuffer pixels; the caller pops it. */
    private void pixels(GuiGraphicsExtractor context) {
        context.pose().pushMatrix();
        context.pose().scale(1f / scale, 1f / scale);
    }

    private void shape(GuiGraphicsExtractor context, float x, float y, float w, float h, float radius, int argb,
                       boolean continuous) {
        pixels(context);
        int x0 = px(x);
        int y0 = px(y);
        int width = px(x + w) - x0;
        int height = px(y + h) - y0;
        if (continuous) {
            Shapes.smooth(context, x0, y0, width, height, radius * scale, argb);
        } else {
            Shapes.round(context, x0, y0, width, height, radius * scale, argb);
        }
        context.pose().popMatrix();
    }

    private void text(GuiGraphicsExtractor context, String text, float x, float y, float size, int argb) {
        context.pose().pushMatrix();
        context.pose().translate(px(x) / scale, px(y) / scale);
        context.pose().scale(size, size);
        context.text(font, text, 0, 0, argb, true);
        context.pose().popMatrix();
    }

    private void image(GuiGraphicsExtractor context, Identifier texture, float cx, float cy, float size, int argb) {
        image(context, texture, cx, cy, size, argb, ICON_TEXTURE);
    }

    private void image(GuiGraphicsExtractor context, Identifier texture, float cx, float cy, float size, int argb,
                       int textureSize) {
        pixels(context);
        int side = px(size);
        context.blit(RenderPipelines.GUI_TEXTURED, texture, px(cx) - side / 2, px(cy) - side / 2, 0f, 0f, side, side,
                textureSize, textureSize, textureSize, textureSize, argb);
        context.pose().popMatrix();
    }
}
