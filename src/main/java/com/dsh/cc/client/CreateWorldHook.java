package com.dsh.cc.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

/**
 * 点「创建新世界」后直接换成「危机合约」界面。
 *
 * 注意：WorldLauncher 主动打开 CreateWorldScreen 时必须放行，
 * 否则会被这个 hook 再次拦截，造成死循环。
 */
public final class CreateWorldHook {

    private CreateWorldHook() {}

    /** 放行标记：WorldLauncher 主动打开时设为 true */
    public static volatile boolean allowCreateWorldScreen = false;

    private static boolean replacing = false;

    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        Screen screen = event.getScreen();
        if (!screen.getClass().getSimpleName().equals("CreateWorldScreen")) return;

        // 放行：这是我们自己打开的
        if (allowCreateWorldScreen) {
            allowCreateWorldScreen = false;
            return;
        }

        if (replacing) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return;

        replacing = true;
        try {
            mc.execute(() -> {
                try {
                    if (mc.screen == screen) {
                        mc.setScreen(new MenuContractScreen(
                                new net.minecraft.client.gui.screens.TitleScreen(),
                                ids -> com.dsh.cc.PendingContracts.set(ids)));
                    }
                } catch (Throwable ignored) {
                } finally {
                    replacing = false;
                }
            });
        } catch (Throwable t) {
            replacing = false;
        }
    }
}
