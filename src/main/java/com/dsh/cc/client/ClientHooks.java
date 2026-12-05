package com.dsh.cc.client;

import net.minecraft.client.Minecraft;

import java.lang.reflect.Field;

/**
 * 客户端入口。
 */
public final class ClientHooks {

    private ClientHooks() {}

    /**
     * 打开合约选择界面。
     */
    public static void openContractScreen() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof ContractScreen) return;

        // 1. 先释放鼠标 —— 关键！否则光标被锁在屏幕中心
        releaseMouse(mc);

        // 2. 创建并补上 minecraft 字段（防 NPE）
        ContractScreen screen = new ContractScreen();
        try {
            Field f = net.minecraft.client.gui.screens.Screen.class.getDeclaredField("minecraft");
            f.setAccessible(true);
            f.set(screen, mc);
        } catch (Throwable ignored) {
        }

        // 3. 打开
        mc.setScreen(screen);

        // 4. 再释放一次（setScreen 后鼠标状态可能被重置）
        releaseMouse(mc);
    }

    /** 通过反射调用 MouseHandler.releaseMouse()，兼容不同访问级别 */
    private static void releaseMouse(Minecraft mc) {
        try {
            Class<?> cls = mc.mouseHandler.getClass();
            while (cls != null) {
                try {
                    var m = cls.getDeclaredMethod("releaseMouse");
                    m.setAccessible(true);
                    m.invoke(mc.mouseHandler);
                    return;
                } catch (NoSuchMethodException e) {
                    cls = cls.getSuperclass();
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /** 当前是否运行在客户端 */
    public static boolean isClient() {
        return Minecraft.getInstance() != null;
    }
}
