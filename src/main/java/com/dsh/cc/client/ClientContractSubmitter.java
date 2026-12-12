package com.dsh.cc.client;

import com.dsh.cc.ContingencyContract;
import com.dsh.cc.PendingContracts;
import com.dsh.cc.network.ContractSelectMessage;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

/**
 * 客户端进世界后，把"创建世界前选的词条"提交给服务端。
 *
 * 为什么需要：
 *   PendingContracts 是纯内存静态列表，只在客户端进程写入；
 *   服务端进程里的那份永远为空，PlayerEvents.onLogin 的 PendingContracts.has()
 *   永远 false —— 词条从来没被应用。必须主动推一次。
 *
 * 单机（内存连接）下也会走这条路径：payload 直接在内存中传递。
 */
public final class ClientContractSubmitter {

    private ClientContractSubmitter() {}

    @SubscribeEvent
    public static void onLoggingIn(ClientPlayerNetworkEvent.LoggingIn event) {
        submitIfPending();
    }

    @SubscribeEvent
    public static void onClone(ClientPlayerNetworkEvent.Clone event) {
        // 维度切换/重生后补推一次，服务端已有词条时会直接忽略并回推现状
        submitIfPending();
    }

    /** 有待应用的词条就提交，无论是否真的有待处理都推一次（服务端会判断） */
    public static void submitIfPending() {
        try {
            var ids = PendingContracts.get();
            if (ids.isEmpty()) return;

            ContingencyContract.LOG.info("[CC] 客户端提交 {} 条词条给服务端", ids.size());
            ContractSelectMessage.sendToServer(ids);

            // 不清空 PendingContracts：万一提交失败，重连时还能再试
            // 服务端应用成功后会回推 ClientRunState，UI 即有数据
        } catch (Throwable t) {
            ContingencyContract.LOG.warn("[CC] 提交词条异常", t);
        }
    }
}
