package jp.mya.glassgui.mixin.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.trading.MerchantOffers;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import jp.mya.glassgui.client.SoldOutOffer;
import jp.mya.glassgui.client.api.ReGlassConfig;

@Mixin(MerchantScreen.class)
public abstract class MerchantScreenMixin extends AbstractContainerScreen<MerchantMenu> implements SoldOutOffer {
    @Shadow @Final private static Component TRADES_LABEL;
    @Shadow private int shopItem;

    protected MerchantScreenMixin(MerchantMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Inject(method = "extractLabels", at = @At("HEAD"), cancellable = true)
    private void mya_glass_gui$extractLabels(GuiGraphicsExtractor context, int mouseX, int mouseY, CallbackInfo ci) {
        ReGlassConfig cfg = ReGlassConfig.INSTANCE;
        if (!cfg.features.enableRedesign || !cfg.features.containers) {
            return;
        }

        Component titleText = this.title;
        int traderLevel = this.menu.getTraderLevel();
        if (traderLevel > 0 && traderLevel <= 5 && this.menu.showProgressBar()) {
            titleText = Component.translatable(
                    "merchant.title",
                    this.title,
                    Component.translatable("merchant.level." + traderLevel));
        }

        int titleWidth = this.font.width(titleText);
        context.text(this.font, titleText, 49 + this.imageWidth / 2 - titleWidth / 2, mya_glass_gui$labelY(6), 0xFFFFFFFF, true);

        int tradesWidth = this.font.width(TRADES_LABEL);
        context.text(this.font, TRADES_LABEL, 49 - tradesWidth / 2, mya_glass_gui$labelY(6), 0xFFFFFFFF, true);
        ci.cancel();
    }

    // Sold out: the arrow stays as it is (no cross) and the result slot turns red instead.
    @Override
    public boolean mya_glass_gui$selectedOfferSoldOut() {
        MerchantOffers offers = this.menu.getOffers();
        return this.shopItem >= 0 && this.shopItem < offers.size() && offers.get(this.shopItem).isOutOfStock()
                && this.menu.slots.size() > 2;
    }

    @Unique
    private int mya_glass_gui$labelY(int y) {
        return y - 2;
    }
}

