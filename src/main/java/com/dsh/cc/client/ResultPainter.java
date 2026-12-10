package com.dsh.cc.client;

import com.dsh.cc.ContractRegistry;
import com.dsh.cc.ContractRegistry.Contract;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * 监听服务端结算信号，打开结算画面。
 *
 * 服务端在末影龙死亡时发送：
 *   [隐藏] CCRESULT:<score>:<deaths>:<id1,id2,...>
 */
public final class ResultPainter {

    private static final String TAG = "\u00a7zCCRESULT:";
    private static final String TAG2 = "CCRESULT:";

    private static String pending = null;

    private ResultPainter() {}

    /** 拦截聊天消息 */
    @SubscribeEvent
    public static void onChat(ClientChatReceivedEvent event) {
        String raw;
        try {
            raw = event.getMessage().getString();
        } catch (Throwable t) {
            return;
        }
        if (raw == null) return;

        int idx = raw.indexOf(TAG2);
        if (idx < 0) return;

        pending = raw.substring(idx + TAG2.length());
        try {
            event.setCanceled(true);   // 不显示给玩家
        } catch (Throwable ignored) {
        }
    }

    /** 下一 tick 打开界面 */
    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        if (pending == null) return;
        String payload = pending;
        pending = null;

        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) return;

        try {
            // score:deaths:id1,id2,...
            String[] parts = payload.split(":", 3);
            int score = parts.length > 0 ? safeInt(parts[0]) : 0;
            int deaths = parts.length > 1 ? safeInt(parts[1]) : 0;
            String ids = parts.length > 2 ? parts[2] : "";

            List<Contract> list = new ArrayList<>();
            if (!ids.isBlank()) {
                for (String id : ids.split(",")) {
                    Contract c = ContractRegistry.byId(id.trim());
                    if (c != null) list.add(c);
                }
            }

            mc.setScreen(new ResultScreen(list)
                    .withMembers(1, 1)
                    .withStage(score / 10));
        } catch (Throwable t) {
            com.dsh.cc.ContingencyContract.LOG.warn(
                    "[\u5371\u673a\u5408\u7ea6] \u7ed3\u7b97\u754c\u9762\u6253\u5f00\u5931\u8d25: {}", t.toString());
        }
    }

    private static int safeInt(String s) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Throwable t) {
            return 0;
        }
    }
}
