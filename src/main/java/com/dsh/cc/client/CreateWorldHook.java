package com.dsh.cc.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

/**
 * 点「创建新世界」→ 弹出合约界面。
 *
 * 但「开始行动」返回主菜单后，玩家会再点一次「创建新世界」，
 * 这时必须放行（否则死循环）。
 */
public final class CreateWorldHook {

    private CreateWorldHook() {}

    /** 被程序主动打开时置 true，完全跳过 */
    public static boolean suppress = false;

    /** 「开始行动」后置 true：下一次 CreateWorldScreen 放行 */
    private static boolean passNext = false;

    /** 由 ActionChoiceScreen 在回主菜单前调用 */
    public static void allowNext() {
        passNext = true;
    }

    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        Screen screen = event.getScreen();
        if (!screen.getClass().getSimpleName().equals("CreateWorldScreen")) return;

        if (suppress) {
            suppress = false;
            return;
        }

        // 「开始行动」之后第一次打开 → 放行
        if (passNext) {
            passNext = false;
            com.dsh.cc.ContingencyContract.LOG.info("[危机合约] 放行 CreateWorldScreen（开始行动后）");
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return;

        com.dsh.cc.ContingencyContract.LOG.info("[危机合约] 拦截 CreateWorldScreen，弹出合约界面");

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
