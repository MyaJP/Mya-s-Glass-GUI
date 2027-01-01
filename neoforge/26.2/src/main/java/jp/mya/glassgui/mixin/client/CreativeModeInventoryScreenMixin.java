package jp.mya.glassgui.mixin.client;

import jp.mya.glassgui.client.GuiPattern;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.CreativeModeTab;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import jp.mya.glassgui.client.api.ReGlassApi;
import jp.mya.glassgui.client.api.ReGlassConfig;
import jp.mya.glassgui.client.api.WidgetStyle;
import jp.mya.glassgui.mixin.accessor.SlotAccessor;

@Mixin(CreativeModeInventoryScreen.class)
public abstract class CreativeModeInventoryScreenMixin extends AbstractContainerScreen<CreativeModeInventoryScreen.ItemPickerMenu> {
    @Shadow private static CreativeModeTab selectedTab;
    @Shadow private EditBox searchBox;
    @Shadow private Slot destroyItemSlot;

    protected CreativeModeInventoryScreenMixin(CreativeModeInventoryScreen.ItemPickerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void mya_glass_gui$alignSearchBox(CallbackInfo ci) {
        ReGlassConfig cfg = ReGlassConfig.INSTANCE;
        if (!cfg.features.enableRedesign || !cfg.features.containers || this.searchBox == null) {
            return;
        }

        this.searchBox.setY(this.topPos + 4);
        if (GuiPattern.accent()) {
            this.searchBox.setTextColor(GuiPattern.INK);
        }
    }

    @Inject(method = "selectTab", at = @At("TAIL"))
    private void mya_glass_gui$spaceSurvivalTab(CreativeModeTab tab, CallbackInfo ci) {
        ReGlassConfig cfg = ReGlassConfig.INSTANCE;
        if (!cfg.features.enableRedesign || !cfg.features.containers || selectedTab.getType() != CreativeModeTab.Type.INVENTORY) {
            return;
        }

        for (int i = 0; i < this.menu.slots.size(); i++) {
            Slot slot = this.menu.slots.get(i);
            if (slot == this.destroyItemSlot) {
                mya_glass_gui$setSlotPosition(slot, 181, 120);
            } else if (i >= 5 && i <= 8) {
                int armorIndex = i - 5;
                mya_glass_gui$setSlotPosition(slot, 54 + armorIndex / 2 * 54, GuiPattern.plates() ? armorIndex % 2 * 27 : 8 + armorIndex % 2 * 24);
            } else if (i == 45) {
                mya_glass_gui$setSlotPosition(slot, 24, GuiPattern.plates() ? 14 : 22);
            } else if (i >= 36 && i <= 44) {
                mya_glass_gui$setSlotPosition(slot, 9 + (i - 36) * 18, 120);
            } else if (i >= 9 && i <= 35 && !GuiPattern.plates()) {
                // Same hotbar height (120) and plate extents as the item tabs, so nothing moves when switching tabs.
                mya_glass_gui$setSlotPosition(slot, 9 + (i - 9) % 9 * 18, 57 + (i - 9) / 9 * 18);
            }
        }
    }

    @Inject(method = "getTabY", at = @At("HEAD"), cancellable = true)
    private void mya_glass_gui$getTabY(CreativeModeTab tab, CallbackInfoReturnable<Integer> cir) {
        ReGlassConfig cfg = ReGlassConfig.INSTANCE;
        if (!cfg.features.enableRedesign || !cfg.features.containers) {
            return;
        }

        cir.setReturnValue(tab.row() == CreativeModeTab.Row.TOP ? mya_glass_gui$plateMinY() - 36 : mya_glass_gui$plateMaxY() + 4);
    }

    @Inject(method = "extractTabButton", at = @At("HEAD"), cancellable = true)
    private void mya_glass_gui$extractTabButton(GuiGraphicsExtractor context, int mouseX, int mouseY, CreativeModeTab tab, CallbackInfo ci) {
        ReGlassConfig cfg = ReGlassConfig.INSTANCE;
        if (!cfg.features.enableRedesign || !cfg.features.containers) {
            return;
        }

        boolean selected = tab == selectedTab;
        boolean top = tab.row() == CreativeModeTab.Row.TOP;
        int x = this.leftPos + mya_glass_gui$getTabX(tab);
        int y = this.topPos + (top ? mya_glass_gui$plateMinY() - 34 : mya_glass_gui$plateMaxY() + 6);
        int blobX = x + 1;
        int blobY = y + (top ? 5 : 3);

        boolean hovered = mouseX >= blobX && mouseX < blobX + 24 && mouseY >= blobY && mouseY < blobY + 24;
        ReGlassApi.create(context)
                .dimensions(blobX, blobY, 24, 24)
                .cornerRadius(12)
                .hover(selected ? 1f : 0f)
                .style(GuiPattern.tab(selected || hovered, WidgetStyle.create()
                        .tint(0x000000, selected ? 0.22f : 0.12f)
                        .layer(selected ? 3 : 2)))
                .screenSpace()
                .render();

        context.item(tab.getIconItem(), x + 5, y + (top ? 9 : 7));
        ci.cancel();
    }

    @Inject(method = "extractLabels", at = @At("HEAD"), cancellable = true)
    private void mya_glass_gui$extractLabels(GuiGraphicsExtractor context, int mouseX, int mouseY, CallbackInfo ci) {
        ReGlassConfig cfg = ReGlassConfig.INSTANCE;
        if (!cfg.features.enableRedesign || !cfg.features.containers) {
            return;
        }

        if (selectedTab.showTitle()) {
            context.text(this.font, selectedTab.getDisplayName(), 8, 4, GuiPattern.labelColor(), GuiPattern.labelShadow());
        }
        ci.cancel();
    }

    /** Top/bottom of the big glass plate (it grows past the image area on the survival tab); tabs sit outside it. */
    @Unique
    private int mya_glass_gui$plateMinY() {
        int min = 0;
        if (GuiPattern.plates()) {
            return min; // no big plate: the tabs sit right at the image edges
        }
        for (Slot slot : this.menu.slots) {
            if (slot.isActive() && slot.x > -100 && slot.x < this.imageWidth + 100 && slot.y > -100 && slot.y < 600) {
                min = Math.min(min, slot.y - 1 - 7);
            }
        }
        return min;
    }

    @Unique
    private int mya_glass_gui$plateMaxY() {
        int max = this.imageHeight;
        if (GuiPattern.plates()) {
            return max;
        }
        for (Slot slot : this.menu.slots) {
            if (slot.isActive() && slot.x > -100 && slot.x < this.imageWidth + 100 && slot.y > -100 && slot.y < 600) {
                max = Math.max(max, slot.y + 17 + 5);
            }
        }
        return max;
    }

    @Unique
    private void mya_glass_gui$setSlotPosition(Slot slot, int x, int y) {
        ((SlotAccessor) slot).mya_glass_gui$setX(x);
        ((SlotAccessor) slot).mya_glass_gui$setY(y);
    }

    @Unique
    private int mya_glass_gui$getTabX(CreativeModeTab tab) {
        int column = tab.column();
        if (tab.isAlignedRight()) {
            return this.imageWidth - 27 * (7 - column) + 1;
        }
        return 27 * column;
    }
}

