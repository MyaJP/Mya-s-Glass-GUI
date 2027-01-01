package jp.mya.glassgui.client.lens;

/** Implemented on the GUI render state: starts a new stratum above which the slot lens is drawn. */
public interface LensStrata {
    void mya_glass_gui$lensBeforeNextStratum();
}
