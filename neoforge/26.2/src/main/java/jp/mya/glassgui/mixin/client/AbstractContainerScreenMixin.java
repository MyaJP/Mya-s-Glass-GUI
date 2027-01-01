package jp.mya.glassgui.mixin.client;

import jp.mya.glassgui.client.GuiPattern;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.inventory.BeaconMenu;
import net.minecraft.world.inventory.BrewingStandMenu;
import net.minecraft.world.inventory.CrafterMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.inventory.LoomMenu;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import jp.mya.glassgui.client.api.ReGlassApi;
import jp.mya.glassgui.client.api.ReGlassConfig;
import jp.mya.glassgui.client.api.WidgetStyle;
import jp.mya.glassgui.client.ContainerColorContext;
import jp.mya.glassgui.mixin.accessor.ShulkerBoxMenuAccessor;
import jp.mya.glassgui.mixin.accessor.SlotAccessor;

@Mixin(AbstractContainerScreen.class)
public abstract class AbstractContainerScreenMixin<T extends AbstractContainerMenu> extends Screen implements jp.mya.glassgui.client.ContainerPlates {
    @Shadow @Final protected T menu;
    @Shadow protected int titleLabelX;
    @Shadow protected int titleLabelY;
    @Shadow protected int inventoryLabelX;
    @Shadow protected int inventoryLabelY;
    @Shadow protected int imageWidth;
    @Shadow protected int imageHeight;
    @Shadow @Final protected Component playerInventoryTitle;
    @Shadow protected int leftPos;
    @Shadow protected int topPos;

    @Unique private final Map<Slot, int[]> mya_glass_gui$originalSlotPositions = new IdentityHashMap<>();

    protected AbstractContainerScreenMixin(Component title) {
        super(title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void mya_glass_gui$updateContainerSlotLayout(CallbackInfo ci) {
        mya_glass_gui$rememberOriginalSlots();
        ReGlassConfig cfg = ReGlassConfig.INSTANCE;
        if (!cfg.features.enableRedesign || !cfg.features.containers) {
            mya_glass_gui$restoreOriginalSlots();
            return;
        }

        mya_glass_gui$restoreOriginalSlots();
        if (mya_glass_gui$isPlayerInventory()) {
            mya_glass_gui$spaceSurvivalInventorySlots();
            return;
        }

        if (this.menu instanceof BeaconMenu) {
            mya_glass_gui$spaceBeaconSlots();
        } else if (this.menu instanceof BrewingStandMenu) {
            mya_glass_gui$spaceBrewingStandSlots();
        } else if (this.menu instanceof GrindstoneMenu) {
            mya_glass_gui$spaceGrindstoneSlots();
        } else if (this.menu instanceof MerchantMenu) {
            mya_glass_gui$centerMerchantSlots();
        } else if (this.menu instanceof LoomMenu) {
            mya_glass_gui$spaceLoomSlots();
        } else if (this.menu instanceof EnchantmentMenu) {
            mya_glass_gui$spaceEnchantmentSlots();
        } else if (this.menu instanceof AbstractFurnaceMenu) {
            mya_glass_gui$alignFurnaceSlotsToFlame();
        }
        mya_glass_gui$spaceGenericHotbar();
    }

    // Everything of the screen is extracted by now, except the carried item and the tooltip, which stay above the lens.
    @Inject(method = "extractCarriedItem", at = @At("HEAD"))
    private void mya_glass_gui$slotLens(GuiGraphicsExtractor context, int mouseX, int mouseY, CallbackInfo ci) {
        long window = net.minecraft.client.Minecraft.getInstance().getWindow().handle();
        boolean pressed = org.lwjgl.glfw.GLFW.glfwGetMouseButton(window, 0) == org.lwjgl.glfw.GLFW.GLFW_PRESS
                || org.lwjgl.glfw.GLFW.glfwGetMouseButton(window, 1) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
        float dt = (float) jp.mya.glassgui.client.LiquidGlassUniforms.get().getFrameDeltaSeconds();
        if (jp.mya.glassgui.client.lens.SlotLens.get().update(this, dt, pressed)) {
            var state = ((jp.mya.glassgui.mixin.accessor.DrawContextAccessor) context).getGuiRenderState();
            jp.mya.glassgui.client.lens.SlotLensPass.active = jp.mya.glassgui.client.lens.SlotLens.get();
            ((jp.mya.glassgui.client.lens.LensStrata) state).mya_glass_gui$lensBeforeNextStratum();
        }
    }

    // Pattern 2: the whole GUI is one big glass plate; the slot groups are thin recessed plates (not glass).
    // Fallback for screens whose extractBackground does not reach Screen.extractBackground.
    @Inject(method = "extractContents", at = @At("HEAD"), require = 0)
    private void mya_glass_gui$platesFallback(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (jp.mya.glassgui.client.PlateFrame.drawn) {
            jp.mya.glassgui.client.PlateFrame.drawn = false;
        } else {
            this.mya_glass_gui$drawPlates(context);
        }
        // What is on screen up to here is the slot lens's backdrop; slots, items and labels come after.
        ReGlassConfig cfg = ReGlassConfig.INSTANCE;
        if (cfg.features.enableRedesign && cfg.features.containers) {
            var state = ((jp.mya.glassgui.mixin.accessor.DrawContextAccessor) context).getGuiRenderState();
            ((jp.mya.glassgui.client.lens.LensStrata) state).mya_glass_gui$backdropBeforeNextStratum();
        }
    }

    // Called from ScreenMixin at the start of the background stratum, so background sprites (arrows, avatar, map) stay above the glass.
    @Override
    public void mya_glass_gui$drawPlates(GuiGraphicsExtractor context) {
        ReGlassConfig marksCfg = ReGlassConfig.INSTANCE;
        mya_glass_gui$drawPlatesOnly(context);
        if (marksCfg.features.enableRedesign && marksCfg.features.containers) {
            jp.mya.glassgui.client.ProgressMarks.draw(context, this.menu, this.leftPos, this.topPos);
        }
    }

    @Unique
    private void mya_glass_gui$drawPlatesOnly(GuiGraphicsExtractor context) {
        ReGlassConfig cfg = ReGlassConfig.INSTANCE;
        if (!cfg.features.enableRedesign || !cfg.features.containers) {
            return;
        }
        jp.mya.glassgui.client.PlateFrame.top = 0;
        jp.mya.glassgui.client.PlateFrame.bottom = 0;
        List<int[]> groups = mya_glass_gui$getSlotGroups();
        final int grow = 3; // same reach as the 22px highlight (3px around the 16px items)
        Slot blocked = jp.mya.glassgui.client.ProgressMarks.blockedResultSlot(this.menu);
        if ((Object) this instanceof jp.mya.glassgui.client.SoldOutOffer offer && offer.mya_glass_gui$selectedOfferSoldOut()) {
            blocked = this.menu.slots.get(2);
        }

        // Pattern 1: no big plate; every slot group is a glass plate of its own.
        if (GuiPattern.plates()) {
            for (int[] group : groups) {
                int gw = group[2] - group[0];
                int gh = group[3] - group[1];
                boolean red = blocked != null && group[0] == blocked.x && group[1] == blocked.y;
                ReGlassApi.create(context)
                        .dimensions(this.leftPos + group[0] - grow, this.topPos + group[1] - grow, gw - 2 + grow * 2, gh - 2 + grow * 2)
                        .cornerRadius(6f)
                        .style(mya_glass_gui$panelStyle(group, gw, gh).wellRed(red ? 0.42f : 0f).layer(2))
                        .screenSpace()
                        .render();
            }
            return;
        }

        // Big plate: the GUI image area, grown to cover every slot group (+ padding).
        int minX = 0;
        int minY = 0;
        int maxX = this.imageWidth;
        int maxY = this.imageHeight;
        for (int[] g : groups) {
            minX = Math.min(minX, g[0] - 7);
            minY = Math.min(minY, g[1] - 7);
            maxX = Math.max(maxX, g[2] + 5);
            maxY = Math.max(maxY, g[3] + 5);
        }
        jp.mya.glassgui.client.PlateFrame.top = this.topPos + minY;
        jp.mya.glassgui.client.PlateFrame.bottom = this.topPos + maxY;
        ReGlassApi.create(context)
                .dimensions(this.leftPos + minX, this.topPos + minY, maxX - minX, maxY - minY)
                // Concentric with the slot wells: their radius (6) plus the gap to the edge.
                .cornerRadius(14f)
                .style(WidgetStyle.create().layer(1))
                .screenSpace()
                .render();

        // Slot groups as recessed plates.
        for (int[] group : groups) {
            int gw = group[2] - group[0];
            int gh = group[3] - group[1];
            boolean red = blocked != null && group[0] == blocked.x && group[1] == blocked.y;
            ReGlassApi.create(context)
                    .dimensions(this.leftPos + group[0] - grow, this.topPos + group[1] - grow, gw - 2 + grow * 2, gh - 2 + grow * 2)
                    .cornerRadius(0f)
                    .style(WidgetStyle.create().well().wellRed(red ? 0.42f : 0f).layer(2).smoothing(0f).shadowColor(0x000000, 0f))
                    .screenSpace()
                    .render();
        }
    }

    @Inject(method = "extractLabels", at = @At("HEAD"), cancellable = true)
    private void mya_glass_gui$hidePlayerInventoryLabels(GuiGraphicsExtractor context, int mouseX, int mouseY, CallbackInfo ci) {
        ReGlassConfig cfg = ReGlassConfig.INSTANCE;
        if (!cfg.features.enableRedesign || !cfg.features.containers) {
            return;
        }

        if (!mya_glass_gui$isPlayerInventory()) {
            context.text(this.font, this.title, mya_glass_gui$labelX(this.titleLabelX), mya_glass_gui$labelY(this.titleLabelY), 0xFFFFFFFF, true);
        }
        ci.cancel();
    }

    @Unique
    private void mya_glass_gui$renderBatchBlobs(GuiGraphicsExtractor context) {
        for (int[] group : mya_glass_gui$getSlotGroups()) {
            mya_glass_gui$renderGroup(context, group);
        }
    }

    @Unique
    private List<int[]> mya_glass_gui$getSlotGroups() {
        List<Slot> slots = new ArrayList<>();
        for (Slot slot : this.menu.slots) {
            // Skip parked slots (e.g. the creative screen moves hidden slots far off-screen).
            boolean nearGui = slot.x > -100 && slot.x < this.imageWidth + 100 && slot.y > -100 && slot.y < 600;
            if (slot.isActive() && nearGui) {
                slots.add(slot);
            }
        }
        slots.sort(Comparator.comparingInt((Slot s) -> s.y).thenComparingInt(s -> s.x));

        List<int[]> groups = new ArrayList<>();
        for (Slot slot : slots) {
            int[] rect = new int[] { slot.x, slot.y, slot.x + 18, slot.y + 18 };
            int target = -1;
            for (int i = 0; i < groups.size(); i++) {
                if (mya_glass_gui$isConnected(groups.get(i), rect)) {
                    target = i;
                    break;
                }
            }

            if (target == -1) {
                groups.add(rect);
                continue;
            }

            int[] group = groups.get(target);
            mya_glass_gui$include(group, rect);
            for (int i = groups.size() - 1; i >= 0; i--) {
                if (i != target && mya_glass_gui$isConnected(group, groups.get(i))) {
                    mya_glass_gui$include(group, groups.remove(i));
                    if (i < target) {
                        target--;
                    }
                }
            }
        }
        groups.sort(Comparator.comparingInt((int[] g) -> g[1]).thenComparingInt(g -> g[0]));
        mya_glass_gui$mergeVillagerCostSlots(groups);
        return mya_glass_gui$removeContainedGroups(groups);
    }

    @Unique
    private boolean mya_glass_gui$isConnected(int[] a, int[] b) {
        boolean overlapsX = a[0] < b[2] && a[2] > b[0];
        boolean overlapsY = a[1] < b[3] && a[3] > b[1];
        boolean touchesX = a[2] == b[0] || b[2] == a[0];
        boolean touchesY = a[3] == b[1] || b[3] == a[1];
        return (touchesX && overlapsY) || (touchesY && overlapsX);
    }

    @Unique
    private void mya_glass_gui$include(int[] target, int[] rect) {
        target[0] = Math.min(target[0], rect[0]);
        target[1] = Math.min(target[1], rect[1]);
        target[2] = Math.max(target[2], rect[2]);
        target[3] = Math.max(target[3], rect[3]);
    }

    @Unique
    private void mya_glass_gui$mergeVillagerCostSlots(List<int[]> groups) {
        if (!(this.menu instanceof MerchantMenu) || this.menu.slots.size() < 2) {
            return;
        }
        Slot first = this.menu.slots.get(0);
        Slot second = this.menu.slots.get(1);
        if (!first.isActive() || !second.isActive()) {
            return;
        }

        int[] merged = new int[] {
                Math.min(first.x, second.x),
                Math.min(first.y, second.y),
                Math.max(first.x, second.x) + 18,
                Math.max(first.y, second.y) + 18
        };
        groups.removeIf(group -> mya_glass_gui$isSingleSlotGroup(group, first) || mya_glass_gui$isSingleSlotGroup(group, second));
        groups.add(merged);
        groups.sort(Comparator.comparingInt((int[] g) -> g[1]).thenComparingInt(g -> g[0]));
    }

    @Unique
    private boolean mya_glass_gui$isSingleSlotGroup(int[] group, Slot slot) {
        return group[0] == slot.x && group[1] == slot.y && group[2] == slot.x + 18 && group[3] == slot.y + 18;
    }

    @Unique
    private void mya_glass_gui$renderGroup(GuiGraphicsExtractor context, int[] group) {
        int groupWidth = group[2] - group[0];
        int groupHeight = group[3] - group[1];
        if (mya_glass_gui$isHotbarGroup(groupWidth, groupHeight)) {
            mya_glass_gui$renderHotbarGroup(context, group);
            return;
        }

        int padding = groupWidth == 18 && groupHeight == 18 ? mya_glass_gui$singleSlotPadding() : 4;
        int x = this.leftPos + group[0] - padding - 1;
        int y = this.topPos + group[1] - padding - 1;
        int width = groupWidth + padding * 2;
        int height = groupHeight + padding * 2;

        ReGlassApi.create(context)
                .dimensions(x, y, width, height)
                .cornerRadius(Math.min(12, Math.max(6, Math.min(width, height) * 0.22f)))
                .style(mya_glass_gui$panelStyle(group, groupWidth, groupHeight).layer(1))
                .screenSpace()
                .render();
    }

    @Unique
    private boolean mya_glass_gui$isHotbarGroup(int groupWidth, int groupHeight) {
        return groupWidth == 162 && groupHeight == 18;
    }

    @Unique
    private void mya_glass_gui$renderHotbarGroup(GuiGraphicsExtractor context, int[] group) {
        ReGlassApi.create(context)
                .dimensions(this.leftPos + group[0] - 4, this.topPos + group[1] - 2, 170, 22)
                .cornerRadius(11)
                .style(WidgetStyle.create()
                        .tint(0x000000, 0.3f)
                        .layer(1))
                .screenSpace()
                .render();
    }

    @Unique
    private WidgetStyle mya_glass_gui$panelStyle() {
        return WidgetStyle.create()
                .tint(0x000000, 0.16f);
    }

    @Unique
    private WidgetStyle mya_glass_gui$panelStyle(int[] group, int groupWidth, int groupHeight) {
        Integer shulkerTint = mya_glass_gui$shulkerMainTint(group, groupWidth, groupHeight);
        if (shulkerTint != null) {
            return WidgetStyle.create().tint(shulkerTint, 0.45f);
        }
        return mya_glass_gui$panelStyle();
    }

    @Unique
    private Integer mya_glass_gui$shulkerMainTint(int[] group, int groupWidth, int groupHeight) {
        if (!(this.menu instanceof ShulkerBoxMenu) || groupWidth != 162 || groupHeight != 54 || group[1] >= 80) {
            return null;
        }

        Container container = ((ShulkerBoxMenuAccessor) this.menu).mya_glass_gui$getContainer();
        DyeColor color = container instanceof ShulkerBoxBlockEntity shulkerBox ? shulkerBox.getColor() : null;
        if (color == null) {
            color = ContainerColorContext.getLastShulkerColor();
        }
        if (color == null) {
            color = mya_glass_gui$shulkerColorFromTitle();
        }
        if (color == null) {
            return 0xFF8E579D;
        }
        return mya_glass_gui$shulkerTintColor(color);
    }

    @Unique
    private DyeColor mya_glass_gui$shulkerColorFromTitle() {
        String title = this.title.getString().toLowerCase(Locale.ROOT).replace('_', ' ');
        DyeColor[] colors = DyeColor.values();
        List<DyeColor> sortedColors = new ArrayList<>(List.of(colors));
        sortedColors.sort(Comparator.comparingInt((DyeColor color) -> color.getName().length()).reversed());
        for (DyeColor color : sortedColors) {
            if (title.contains(color.getName().replace('_', ' '))) {
                return color;
            }
        }
        return null;
    }

    @Unique
    private int mya_glass_gui$shulkerTintColor(DyeColor color) {
        return switch (color) {
            case WHITE -> 0xFFE9ECEC;
            case ORANGE -> 0xFFF07613;
            case MAGENTA -> 0xFFC64FBD;
            case LIGHT_BLUE -> 0xFF3AAFD9;
            case YELLOW -> 0xFFF8C627;
            case LIME -> 0xFF80C71F;
            case PINK -> 0xFFF38BAA;
            case GRAY -> 0xFF474F52;
            case LIGHT_GRAY -> 0xFF9D9D97;
            case CYAN -> 0xFF169C9C;
            case PURPLE -> 0xFF8932B8;
            case BLUE -> 0xFF3C44AA;
            case BROWN -> 0xFF835432;
            case GREEN -> 0xFF5E7C16;
            case RED -> 0xFFB02E26;
            case BLACK -> 0xFF1D1D21;
        };
    }

    @Unique
    private int mya_glass_gui$singleSlotPadding() {
        return this.menu instanceof BeaconMenu ? 2 : 3;
    }

    @Unique
    private int mya_glass_gui$labelY(int y) {
        if (this.menu instanceof LoomMenu) {
            return 32;
        }
        if (this.menu instanceof CraftingMenu
                || this.menu instanceof CrafterMenu
                || this.menu instanceof DispenserMenu) {
            return y - 4;
        }
        if (this.menu instanceof BrewingStandMenu) {
            return y - 10;
        }
        return y - 2;
    }

    @Unique
    private int mya_glass_gui$labelX(int x) {
        if (this.menu instanceof LoomMenu) {
            return -8;
        }
        return x;
    }

    @Unique
    private void mya_glass_gui$rememberOriginalSlots() {
        for (Slot slot : this.menu.slots) {
            mya_glass_gui$originalSlotPositions.computeIfAbsent(slot, s -> new int[] { s.x, s.y });
        }
    }

    @Unique
    private void mya_glass_gui$restoreOriginalSlots() {
        for (Map.Entry<Slot, int[]> entry : mya_glass_gui$originalSlotPositions.entrySet()) {
            mya_glass_gui$setSlotPosition(entry.getKey(), entry.getValue()[0], entry.getValue()[1]);
        }
    }

    @Unique
    private void mya_glass_gui$spaceSurvivalInventorySlots() {
        for (int i = 5; i <= 8; i++) {
            mya_glass_gui$setSlotPosition(i, 8, 2 + (i - 5) * 18);
        }
        mya_glass_gui$setSlotPosition(45, 69, 56);
        for (int i = 36; i <= 44; i++) {
            mya_glass_gui$setSlotPosition(i, 8 + (i - 36) * 18, 150);
        }
    }

    @Unique
    private void mya_glass_gui$spaceGenericHotbar() {
        List<Slot> candidates = new ArrayList<>();
        int bestY = Integer.MIN_VALUE;
        for (Slot slot : this.menu.slots) {
            int containerSlot = slot.getContainerSlot();
            if (!slot.isActive() || containerSlot < 0 || containerSlot > 8) {
                continue;
            }
            if (slot.y > bestY) {
                bestY = slot.y;
            }
        }
        if (bestY == Integer.MIN_VALUE) {
            return;
        }
        for (Slot slot : this.menu.slots) {
            int containerSlot = slot.getContainerSlot();
            if (slot.isActive() && containerSlot >= 0 && containerSlot <= 8 && slot.y == bestY) {
                candidates.add(slot);
            }
        }
        if (candidates.size() != 9) {
            return;
        }
        candidates.sort(Comparator.comparingInt(Slot::getContainerSlot));
        for (Slot slot : candidates) {
            int[] original = mya_glass_gui$originalSlotPositions.get(slot);
            if (original != null) {
                mya_glass_gui$setSlotPosition(slot, original[0], original[1] + 8);
            }
        }
    }

    @Unique
    private void mya_glass_gui$spaceBrewingStandSlots() {
        mya_glass_gui$setSlotPosition(0, 46, 45);
        mya_glass_gui$setSlotPosition(1, 79, 51);
        mya_glass_gui$setSlotPosition(2, 112, 45);
        mya_glass_gui$setSlotPosition(3, 79, 10);
        mya_glass_gui$setSlotPosition(4, 23, 26);
    }

    // The vanilla flame sprite is 1px left of the input/fuel slot centre; keep the flame where vanilla draws it and move the slots.
    @Unique
    private void mya_glass_gui$alignFurnaceSlotsToFlame() {
        for (int i = 0; i < 2 && i < this.menu.slots.size(); i++) {
            Slot slot = this.menu.slots.get(i);
            int[] original = mya_glass_gui$originalSlotPositions.get(slot);
            if (original != null) {
                mya_glass_gui$setSlotPosition(slot, original[0] - 1, original[1]);
            }
        }
    }

    @Unique
    private void mya_glass_gui$spaceBeaconSlots() {
        mya_glass_gui$setSlotPosition(0, 143, 107);
    }

    // Vanilla's payment + result slots sit 1px left of the title and XP bar above them.
    @Unique
    private void mya_glass_gui$centerMerchantSlots() {
        for (int i = 0; i < 3 && i < this.menu.slots.size(); i++) {
            Slot slot = this.menu.slots.get(i);
            int[] original = mya_glass_gui$originalSlotPositions.get(slot);
            if (original != null) {
                mya_glass_gui$setSlotPosition(slot, original[0] + 1, original[1]);
            }
        }
    }

    @Unique
    private void mya_glass_gui$spaceGrindstoneSlots() {
        mya_glass_gui$setSlotPosition(0, 40, 42);
        mya_glass_gui$setSlotPosition(1, 58, 42);
    }

    @Unique
    private void mya_glass_gui$spaceLoomSlots() {
        mya_glass_gui$setSlotPosition(0, -4, 48);
        mya_glass_gui$setSlotPosition(1, 14, 48);
        mya_glass_gui$setSlotPosition(2, 32, 48);
        mya_glass_gui$setSlotPosition(3, 139, 48);
    }

    @Unique
    private void mya_glass_gui$spaceEnchantmentSlots() {
        mya_glass_gui$setSlotPosition(0, 15, 52);
        mya_glass_gui$setSlotPosition(1, 33, 52);
    }

    @Unique
    private List<int[]> mya_glass_gui$removeContainedGroups(List<int[]> groups) {
        List<int[]> result = new ArrayList<>();
        for (int i = 0; i < groups.size(); i++) {
            int[] group = groups.get(i);
            boolean contained = false;
            for (int j = 0; j < groups.size(); j++) {
                if (i != j && mya_glass_gui$containsWithPadding(groups.get(j), group)) {
                    contained = true;
                    break;
                }
            }
            if (!contained) {
                result.add(group);
            }
        }
        return result;
    }

    @Unique
    private boolean mya_glass_gui$containsWithPadding(int[] outer, int[] inner) {
        int outerWidth = outer[2] - outer[0];
        int outerHeight = outer[3] - outer[1];
        int innerWidth = inner[2] - inner[0];
        int innerHeight = inner[3] - inner[1];
        if (outerWidth <= innerWidth && outerHeight <= innerHeight) {
            return false;
        }
        int outerPadding = outerWidth == 18 && outerHeight == 18 ? mya_glass_gui$singleSlotPadding() : 4;
        int innerPadding = innerWidth == 18 && innerHeight == 18 ? mya_glass_gui$singleSlotPadding() : 4;
        return outer[0] - outerPadding <= inner[0] - innerPadding
                && outer[1] - outerPadding <= inner[1] - innerPadding
                && outer[2] + outerPadding >= inner[2] + innerPadding
                && outer[3] + outerPadding >= inner[3] + innerPadding;
    }

    @Unique
    private void mya_glass_gui$setSlotPosition(int index, int x, int y) {
        if (index < 0 || index >= this.menu.slots.size()) {
            return;
        }
        mya_glass_gui$setSlotPosition(this.menu.slots.get(index), x, y);
    }

    @Unique
    private void mya_glass_gui$setSlotPosition(Slot slot, int x, int y) {
        ((SlotAccessor) slot).mya_glass_gui$setX(x);
        ((SlotAccessor) slot).mya_glass_gui$setY(y);
    }

    @Unique
    private boolean mya_glass_gui$isPlayerInventory() {
        return (Object) this instanceof InventoryScreen;
    }
}
