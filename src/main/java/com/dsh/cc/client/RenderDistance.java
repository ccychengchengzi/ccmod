package com.dsh.cc.client;

import com.dsh.cc.ContractRegistry.Effect;
import com.dsh.cc.RunManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * 迷雾 / 黑暗：压缩客户端渲染距离。
 *
 *   迷雾 → 24 格（约 1.5 区块）
 *   黑暗 → 16 格（1 区块）
 *
 * 用 ClientTickEvent（NeoForge 1.20.4 提供，包名 net.neoforged.neoforge.client.event）。
 * 如果该事件不存在，整个类不会被加载（主类里用反射挂载）。
 */
public final class RenderDistance {

    private RenderDistance() {}

    /** 原始渲染距离，未生效时为 -1 */
    private static int saved = -1;

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.options == null || mc.player == null) return;

        LocalPlayer p = mc.player;
        int target = -1;

        if (RunManager.has(p, Effect.DARK)) {
            target = 1;          // 1 区块 ≈ 16 格
        } else if (RunManager.has(p, Effect.FOG)) {
            target = 2;          // 2 区块 ≈ 32 格，接近 24 格的雾感
        }

        if (target > 0) {
            if (saved < 0) {
                saved = mc.options.renderDistance().get();
            }
            if (mc.options.renderDistance().get() != target) {
                mc.options.renderDistance().set(target);
            }
        } else if (saved >= 0) {
            mc.options.renderDistance().set(saved);
            saved = -1;
        }
    }
}
