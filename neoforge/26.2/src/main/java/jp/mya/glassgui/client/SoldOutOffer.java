package jp.mya.glassgui.client;

/** Implemented by MerchantScreenMixin so the result slot of a sold-out trade can be washed red. */
public interface SoldOutOffer {
    boolean mya_glass_gui$selectedOfferSoldOut();
}
