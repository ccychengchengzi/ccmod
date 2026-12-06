package com.dsh.cc.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

/**
 * 点「创建新世界」时：如果还没选过合约，就换成合约界面；
 * 如果已经选过了，就放行原版建世界界面。
 */
public final class CreateWorldHook {

    private CreateWorldHook() {}

    /** 被程序主动打开时置 true，完全跳过 */
    public static boolean suppress = false;

    /** 是否已经选过合约（选过一次就不再拦截） */
    private static boolean hasInvokedOnce = false;

    public static void markInvoked() {
        hasInvokedOnce = true;
    }

    public static void resetInvoked() {
        hasInvokedOnce = false;
    }

    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        Screen screen = event.getScreen();
        if (!screen.getClass().getSimpleName().equals("CreateWorldScreen")) return;

        // 放行
        if (suppress) {
            suppress = false;
            return;
        }

        // 已经选过合约 → 放行，让玩家正常建世界
        if (hasInvokedOnce) {
            com.dsh.cc.ContingencyContract.LOG.info("[危机合约] 已选过合约，放行 CreateWorldScreen");
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return;

        com.dsh.cc.ContingencyContract.LOG.info("[危机合约] 首次创建，替换为合约界面");

        mc.execute(() -> {
            try {
                if (mc.screen == screen) {
                    mc.setScreen(new MenuContractScreen(
                            new net.minecraft.client.gui.screens.TitleScreen(),
                            ids -> {
                                com.dsh.cc.PendingContracts.set(ids);
                                markInvoked();
                            }));
                }
            } catch (Throwable t) {
                com.dsh.cc.ContingencyContract.LOG.warn("[危机合约] 替换失败: {}", t.toString());
            }
        });
    }
}
