package com.dsh.cc.client;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

/**
 * 在「创建新世界」界面加一个「合约」按钮。
 *
 * 用 ScreenEvent.Init.Post 监听（NeoForge 1.20.4 提供），
 * 不重做界面，只挂一个按钮进去。
 */
public final class CreateWorldHook {

    private CreateWorldHook() {}

    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        var screen = event.getScreen();
        String cls = screen.getClass().getSimpleName();

        // 只处理原版创建世界界面
        if (!cls.equals("CreateWorldScreen")) return;

        // 在底部加按钮（避开原版按钮区）
        int bx = screen.width - 154;
        int by = screen.height - 28;

        try {
            var btn = net.minecraft.client.gui.components.Button.builder(
                            Component.literal("合约"),
                            b -> Minecraft.getInstance().setScreen(new MenuContractScreen(screen, ids -> {
                                // 把选好的合约写进存档
                                try {
                                    com.dsh.cc.PendingContracts.set(ids);
                                } catch (Throwable ignored) {
                                }
                            })))
                    .bounds(bx, by, 72, 20)
                    .build();
            event.addListener(btn);
        } catch (Throwable ignored) {
        }
    }
}
