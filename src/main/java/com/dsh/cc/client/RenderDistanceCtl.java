package com.dsh.cc.client;

import com.dsh.cc.ContractRegistry.Effect;
import com.dsh.cc.RunManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;

/**
 * 迷雾 / 黑暗：压缩客户端渲染距离（真实视野半径）。
 *
 *   迷雾 → 32 格（2 区块）
 *   黑暗 → 16 格（1 区块）
 *
 * 用玩家 tick 驱动（LivingEvent.LivingTickEvent 在客户端也会触发）。
 */
public final class RenderDistanceCtl {

    private static int saved = -1;

    private RenderDistanceCtl() {}

    @SubscribeEvent
    public static void onPlayerTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof LocalPlayer p)) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.options == null) return;

        int target = 0;
        if (RunManager.has(p, Effect.DARK)) {
            target = 1;      // 1 区块 = 16 格
        } else if (RunManager.has(p, Effect.FOG)) {
            target = 2;      // 32 格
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
