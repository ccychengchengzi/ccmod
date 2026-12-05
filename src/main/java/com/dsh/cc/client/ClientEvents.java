package com.dsh.cc.client;

import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * 客户端事件：把「打开界面」延迟到主线程 tick 里执行，避免线程问题。
 */
@EventBusSubscriber(modid = "ccmod", value = Dist.CLIENT)
public final class ClientEvents {

    private static volatile boolean pendingOpen = false;

    private ClientEvents() {}

    /** 命令调用这里，只是挂个标志，真正的 setScreen 在 tick 里做 */
    public static void requestOpen() {
        pendingOpen = true;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (!pendingOpen) return;
        pendingOpen = false;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        if (mc.screen instanceof ContractScreen) return;

        // 关键：先释放鼠标，再打开界面
        mc.mouseHandler.releaseMouse();
        mc.setScreen(new ContractScreen());
    }
}
