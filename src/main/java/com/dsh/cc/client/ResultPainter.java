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
 * 服务端发送：CCRESULT:<score>:<id1,id2,...>
 * 参战者与伤害数据由客户端从同步进来的玩家信息里读取。
 */
public final class ResultPainter {

    private static String pending = null;

    private ResultPainter() {}

    @SubscribeEvent
    public static void onChat(ClientChatReceivedEvent event) {
        String raw;
        try {
            raw = event.getMessage().getString();
        } catch (Throwable t) {
            return;
        }
        if (raw == null) return;

        int idx = raw.indexOf("CCRESULT:");
        if (idx < 0) return;

        pending = raw.substring(idx + "CCRESULT:".length());
        try {
            event.setCanceled(true);   // 不显示在聊天栏
        } catch (Throwable ignored) {
        }
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        if (pending == null) return;
        String payload = pending;
        pending = null;

        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) return;

        try {
            // 格式: score|id1,id2,...|uuid,name,dmg,deaths;...
            String[] parts = payload.split("\\|", -1);
            int score = parts.length > 0 ? safeInt(parts[0]) : 0;
            String ids = parts.length > 1 ? parts[1] : "";
            String fighters = parts.length > 2 ? parts[2] : "";

            List<Contract> list = new ArrayList<>();
            if (!ids.isBlank()) {
                for (String id : ids.split(",")) {
                    Contract c = ContractRegistry.byId(id.trim());
                    if (c != null) list.add(c);
                }
            }

            RunStatsClient.parseAndSet(fighters);

            ResultScreen rs = new ResultScreen(list)
                    .withFighters(RunStatsClient.get())
                    .withStage(Math.max(1, score / 10));
            mc.setScreen(rs);

        } catch (Throwable t) {
            com.dsh.cc.ContingencyContract.LOG.warn(
                    "[\u5371\u673a\u5408\u7ea6] \u7ed3\u7b97\u754c\u9762\u6253\u5f00\u5931\u8d25: {}", t.toString());
        }
    }

    /** 从在线玩家列表 + 本地统计收集参战者 */
    public static List<ResultScreen.Fighter> collectFighters(Minecraft mc) {
        List<ResultScreen.Fighter> out = new ArrayList<>();
        try {
            var stats = com.dsh.cc.RunStatsClient.get();
            if (stats != null && !stats.isEmpty()) {
                out.addAll(stats);
                return out;
            }
        } catch (Throwable ignored) {
        }

        // 兜底：把在线玩家当参战者（伤害 0）
        try {
            if (mc.getConnection() != null) {
                for (var info : mc.getConnection().getOnlinePlayers()) {
                    out.add(new ResultScreen.Fighter(
                            info.getProfile().getId(),
                            info.getProfile().getName(), 0f, 0));
                }
            }
        } catch (Throwable ignored) {
        }
        if (out.isEmpty() && mc.player != null) {
            out.add(new ResultScreen.Fighter(mc.player.getUUID(),
                    mc.player.getGameProfile().getName(), 0f, 0));
        }
        return out;
    }

    private static int safeInt(String s) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Throwable t) {
            return 0;
        }
    }
}
