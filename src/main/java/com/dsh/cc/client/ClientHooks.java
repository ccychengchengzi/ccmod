package com.dsh.cc.client;

import net.minecraft.client.Minecraft;

/**
 * 客户端入口。
 * 所有异常都吞掉，保证不因为辅助功能失败而影响界面打开。
 */
public final class ClientHooks {

    private ClientHooks() {}

    public static void openContractScreen() {
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null) return;
            if (mc.screen instanceof ContractScreen) return;

            // 释放鼠标（失败也没关系）
            try {
                MouseGrabHelper.ensureGuiCursor(mc);
            } catch (Throwable ignored) {
            }

            ContractScreen screen = new ContractScreen();

            // 兜底赋值 minecraft 字段
            try {
                Class<?> cls = screen.getClass();
                while (cls != null && cls != Object.class) {
                    for (var f : cls.getDeclaredFields()) {
                        if (f.getType() == Minecraft.class) {
                            f.setAccessible(true);
                            f.set(screen, mc);
                        }
                    }
                    cls = cls.getSuperclass();
                }
            } catch (Throwable ignored) {
            }

            mc.setScreen(screen);
        } catch (Throwable ignored) {
            // 绝不向外抛
        }
    }

    public static boolean isClient() {
        return Minecraft.getInstance() != null;
    }
}
