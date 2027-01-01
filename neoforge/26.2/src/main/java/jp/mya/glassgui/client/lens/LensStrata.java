package jp.mya.glassgui.client.lens;

/** Implemented on the GUI render state: starts a new stratum above which the slot lens is drawn. */
public interface LensStrata {
    void mya_glass_gui$lensBeforeNextStratum();

    /** Starts a new stratum and marks it as the first with slot contents: the screen is saved just before it. */
    void mya_glass_gui$backdropBeforeNextStratum();
}
