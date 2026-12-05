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

        ContractScreen screen = new ContractScreen();

        // 关键：某些情况下 Screen.minecraft 没有被赋值，
        // 导致 renderBackground / narrator 等访问时 NPE。
        // 这里用反射强制设置。
        try {
            Field f = net.minecraft.client.gui.screens.Screen.class.getDeclaredField("minecraft");
            f.setAccessible(true);
            f.set(screen, mc);
        } catch (Throwable ignored) {
        }

        mc.setScreen(screen);
    }

    /** 当前是否运行在客户端 */
    public static boolean isClient() {
        return Minecraft.getInstance() != null;
    }
}
