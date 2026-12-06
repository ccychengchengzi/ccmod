package com.dsh.cc.client;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * 「开始行动」后的选择界面：创建新世界 / 返回。
 *
 * 点「创建新世界」→ 打开原版创建世界界面（不再反射构造）
 * 点「返回」→ 回到上一界面
 */
public final class WorldLauncher {

    private static final org.slf4j.Logger LOG = com.dsh.cc.ContingencyContract.LOG;

    private WorldLauncher() {}

    /** 打开选择界面 */
    public static void create(Minecraft mc) {
        if (mc == null) return;
        try {
            mc.setScreen(new ActionChoiceScreen());
        } catch (Throwable t) {
            LOG.warn("[危机合约] 打开选择界面失败: {}", t.toString());
        }
    }

    /** 直接打开原版创建世界（由「创建新世界」按钮调用） */
    public static void openVanillaCreateWorld(Minecraft mc) {
        if (mc == null) return;
        LOG.info("[危机合约] 打开原版创建世界界面");
        try {
            // 放行：让 CreateWorldHook 不要拦截
            CreateWorldHook.suppress = true;

            // 回主菜单，让玩家自己点「单人游戏 → 创建新的世界」
            mc.setScreen(new net.minecraft.client.gui.screens.TitleScreen());
            LOG.info("[危机合约] 已回主菜单，请点「单人游戏 → 创建新的世界」");
            return;
        } catch (Throwable t) {
            LOG.warn("[危机合约] 打开失败: {}", t.toString());
        }

        // 兜底
        try {
            mc.setScreen(new net.minecraft.client.gui.screens.worldselection.SelectWorldScreen(null));
        } catch (Throwable ignored) {
        }
    }
}
