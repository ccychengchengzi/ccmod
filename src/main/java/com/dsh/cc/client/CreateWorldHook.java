package com.dsh.cc.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

/**
 * 点「创建新世界」后换成「危机合约」界面。
 *
 * 放行机制：
 *   WorldLauncher 打开 CreateWorldScreen 之前会把 suppress 设为 true，
 *   hook 看到 suppress=true 就完全跳过，不再替换。
 */
public final class CreateWorldHook {

    private CreateWorldHook() {}

    /** 被 WorldLauncher 主动打开时，这里为 true → 完全跳过 hook */
    public static boolean suppress = false;

    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        Screen screen = event.getScreen();
        if (!screen.getClass().getSimpleName().equals("CreateWorldScreen")) return;

        // 放行：不替换、不延迟
        if (suppress) {
            com.dsh.cc.ContingencyContract.LOG.info("[危机合约] hook 放行 CreateWorldScreen");
            suppress = false;
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return;

        com.dsh.cc.ContingencyContract.LOG.info("[危机合约] hook 拦截 CreateWorldScreen，替换为合约界面");

        mc.execute(() -> {
            try {
                if (mc.screen == screen) {
                    mc.setScreen(new MenuContractScreen(
                            new net.minecraft.client.gui.screens.TitleScreen(),
                            ids -> com.dsh.cc.PendingContracts.set(ids)));
                }
            } catch (Throwable t) {
                com.dsh.cc.ContingencyContract.LOG.warn("[危机合约] 替换失败: {}", t.toString());
            }
        });
    }
}
