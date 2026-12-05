package com.dsh.cc.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;

import java.lang.reflect.Method;

/**
 * 鼠标抓取控制。
 * MC 有两种光标：
 *   - 游戏模式：GLFW_CURSOR_DISABLED，光标被锁在中心（准星）
 *   - GUI 模式：GLFW_CURSOR_NORMAL，显示系统桌面光标
 *
 * 我们的界面要的是后者，所以每帧确保 MouseHandler 处于未抓取状态。
 */
public final class MouseGrabHelper {

    private MouseGrabHelper() {}

    /** 确保当前是 GUI 模式（显示系统光标） */
    public static void ensureGuiCursor(Minecraft mc) {
        if (mc == null || mc.mouseHandler == null) return;
        try {
            invokeNoArgOrFalse(mc.mouseHandler, "releaseMouse");
            invokeSetGrabbed(mc.mouseHandler, false);
        } catch (Throwable ignored) {
        }
    }

    /** 找 setMouseGrabbed(boolean) / setGrabbed(boolean) 并调用 */
    private static boolean invokeSetGrabbed(MouseHandler mh, boolean value) {
        Class<?> cls = mh.getClass();
        while (cls != null && cls != Object.class) {
            for (Method m : cls.getDeclaredMethods()) {
                if (m.getParameterCount() != 1) continue;
                if (m.getParameterTypes()[0] != boolean.class) continue;
                String n = m.getName().toLowerCase();
                if (n.contains("grabbed") || n.equals("setmousegrabbed")) {
                    try {
                        m.setAccessible(true);
                        m.invoke(mh, value);
                        return true;
                    } catch (Throwable ignored) {
                    }
                }
            }
            cls = cls.getSuperclass();
        }
        return false;
    }

    /** 调用无参方法（如 releaseMouse） */
    private static boolean invokeNoArgOrFalse(MouseHandler mh, String name) {
        Class<?> cls = mh.getClass();
        while (cls != null && cls != Object.class) {
            for (Method m : cls.getDeclaredMethods()) {
                if (m.getName().equals(name) && m.getParameterCount() == 0) {
                    try {
                        m.setAccessible(true);
                        m.invoke(mh);
                        return true;
                    } catch (Throwable ignored) {
                    }
                }
            }
            cls = cls.getSuperclass();
        }
        return false;
    }
}
