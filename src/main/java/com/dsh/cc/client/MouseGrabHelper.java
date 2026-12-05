package com.dsh.cc.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;

import java.lang.reflect.Method;

/**
 * 鼠标抓取控制。
 * MC 两种光标：
 *   - 游戏模式：GLFW_CURSOR_DISABLED，光标锁在中心
 *   - GUI 模式：GLFW_CURSOR_NORMAL，显示系统桌面光标
 */
public final class MouseGrabHelper {

    private MouseGrabHelper() {}

    /** 确保当前是 GUI 模式（显示系统光标）。任何异常都吞掉。 */
    public static void ensureGuiCursor(Minecraft mc) {
        if (mc == null) return;
        try {
            Object mh = mc.mouseHandler;
            if (mh == null) return;
            // 1. 先试 setMouseGrabbed(false) / setGrabbed(false)
            invokeBoolean(mh, false);
            // 2. 再试无参 releaseMouse()
            invokeNoArg(mh, "releaseMouse");
        } catch (Throwable ignored) {
        }
    }

    private static void invokeBoolean(Object target, boolean value) {
        Class<?> cls = target.getClass();
        while (cls != null && cls != Object.class) {
            try {
                for (Method m : cls.getDeclaredMethods()) {
                    if (m.getParameterCount() != 1) continue;
                    if (m.getParameterTypes()[0] != boolean.class) continue;
                    String n = m.getName();
                    if (n.equalsIgnoreCase("setMouseGrabbed") || n.equalsIgnoreCase("setGrabbed")) {
                        try {
                            m.setAccessible(true);
                            m.invoke(target, value);
                        } catch (Throwable ignored) {
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
            cls = cls.getSuperclass();
        }
    }

    private static void invokeNoArg(Object target, String name) {
        Class<?> cls = target.getClass();
        while (cls != null && cls != Object.class) {
            try {
                for (Method m : cls.getDeclaredMethods()) {
                    if (m.getName().equals(name) && m.getParameterCount() == 0) {
                        try {
                            m.setAccessible(true);
                            m.invoke(target);
                        } catch (Throwable ignored) {
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
            cls = cls.getSuperclass();
        }
    }
}
