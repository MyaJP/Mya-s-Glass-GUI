package jp.mya.glassgui.client.runtime;

import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

/** Native input differences between Minecraft's SDL and GLFW clients. */
public final class PlatformInput {
    public static final int LEFT_MOUSE_BUTTON = GLFW.GLFW_MOUSE_BUTTON_LEFT;
    public static final int RIGHT_MOUSE_BUTTON = GLFW.GLFW_MOUSE_BUTTON_RIGHT;

    private PlatformInput() {}

    public static boolean isMouseButtonDown(int button) {
        return GLFW.glfwGetMouseButton(Minecraft.getInstance().getWindow().handle(), button) == GLFW.GLFW_PRESS;
    }

    public static boolean isWindowFocused() {
        return GLFW.glfwGetWindowAttrib(Minecraft.getInstance().getWindow().handle(), GLFW.GLFW_FOCUSED) == GLFW.GLFW_TRUE;
    }
}
