package com.dsh.cc.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

/**
 * 点「创建新世界」后，直接把界面换成「危机合约」。
 *
 * 用 ScreenEvent.Init.Post：界面试图打开时我们先接管，
 * 在下一 tick 把当前界面替换掉（避免在 init 中途 setScreen 出错）。
 */
public final class CreateWorldHook {

    private CreateWorldHook() {}

    private static boolean replacing = false;

    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        Screen screen = event.getScreen();
        String cls = screen.getClass().getSimpleName();

        // 只在「创建新世界」界面接管
        if (!cls.equals("CreateWorldScreen")) return;
        if (replacing) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return;

        replacing = true;
        try {
            // 延迟一 tick 替换，避免在 init 流程里 setScreen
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
