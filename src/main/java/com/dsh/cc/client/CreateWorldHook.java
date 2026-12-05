package com.dsh.cc.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

/**
 * 把「创建新世界」按钮的点击拦截到合约界面。
 *
 * 做法：监听 ScreenEvent.Init 后，把原版 CreateWorldScreen 里的
 * "创建" 按钮替换为一个自定义按钮，点击先打开合约界面。
 *
 * 但 CreateWorldScreen 是"创建世界"的配置界面（选种子/模式），
 * 而 TitleScreen（主菜单）上的按钮才是入口。
 * 因此这里在 TitleScreen 上拦截"单人游戏 -> 创建新的世界"。
 */
public final class CreateWorldHook {

    private CreateWorldHook() {}

    /** 在 TitleScreen 和 CreateWorldScreen 都加一个直接入口 */
    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        Screen screen = event.getScreen();
        String cls = screen.getClass().getSimpleName();

        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return;

        // 主菜单：在右下角加"合约"按钮
        if (cls.equals("TitleScreen")) {
            try {
                var btn = net.minecraft.client.gui.components.Button.builder(
                                net.minecraft.network.chat.Component.literal("§6危机合约"),
                                b -> mc.setScreen(new MenuContractScreen(screen, ids -> {
                                    com.dsh.cc.PendingContracts.set(ids);
                                    mc.setScreen(screen);
                                })))
                        .bounds(4, screen.height - 24, 90, 20)
                        .build();
                event.addListener(btn);
            } catch (Throwable ignored) {
            }
            return;
        }

        // 创建世界界面：也加一个入口（选完仍然可以继续建世界）
        if (cls.equals("CreateWorldScreen")) {
            try {
                var btn = net.minecraft.client.gui.components.Button.builder(
                                net.minecraft.network.chat.Component.literal("§6合约"),
                                b -> mc.setScreen(new MenuContractScreen(screen, ids -> {
                                    com.dsh.cc.PendingContracts.set(ids);
                                    mc.setScreen(screen);
                                })))
                        .bounds(screen.width - 154, screen.height - 28, 72, 20)
                        .build();
                event.addListener(btn);
            } catch (Throwable ignored) {
            }
        }
    }
}
