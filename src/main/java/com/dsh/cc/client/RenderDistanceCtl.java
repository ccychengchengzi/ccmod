package com.dsh.cc.client;

import com.dsh.cc.ContractRegistry.Effect;
import com.dsh.cc.RunManager;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * 迷雾 / 黑暗：压缩客户端渲染距离。
 *
 *   黑暗 -> 1 区块（16 格）
 *   迷雾 -> 2 区块（32 格）
 *
 * 用 ClientTickEvent（每 tick 触发，比渲染事件稳定）。
 */
public final class RenderDistanceCtl {

    private static int saved = -1;
    private static int lastApplied = -1;

    private RenderDistanceCtl() {}

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        tick();
    }

    /** 对外接口，也可从 Screen.render 调用 */
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.options == null || mc.player == null) return;
        apply(mc, mc.player);
    }

    private static void apply(Minecraft mc, Player p) {
        int target = 0;
        boolean dark = RunManager.has(p, Effect.DARK);
        boolean fog = RunManager.has(p, Effect.FOG);

        if (dark) {
            target = 1;
        } else if (fog) {
            target = 2;
        }

        if (target == lastApplied) return;

        int before = mc.options.renderDistance().get();
        lastApplied = target;

        if (target > 0) {
            if (saved < 0) saved = before;
            if (before != target) {
                mc.options.renderDistance().set(target);
                com.dsh.cc.ContingencyContract.LOG.info(
                        "[\u5371\u673a\u5408\u7ea6] renderDistance {} -> {} (dark={}, fog={})",
                        before, target, dark, fog);
            }
        } else if (saved >= 0) {
            if (before != saved) {
                mc.options.renderDistance().set(saved);
                com.dsh.cc.ContingencyContract.LOG.info(
                        "[\u5371\u673a\u5408\u7ea6] renderDistance restore {} -> {}",
                        before, saved);
            }
            saved = -1;
        }
    }
}
