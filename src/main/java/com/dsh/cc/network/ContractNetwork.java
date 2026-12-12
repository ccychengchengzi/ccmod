package com.dsh.cc.network;

import com.dsh.cc.ContingencyContract;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * 网络层注册。
 *
 * 只同步"服务端 → 客户端"的方向：把当前玩家已选词条的 id 列表推下去。
 * 客户端据此维护 ClientRunState，供 UI / 渲染使用。
 */
public final class ContractNetwork {

    private ContractNetwork() {}

    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToClient(
                ContractSyncPayload.TYPE,
                ContractSyncPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    // 只会在客户端执行（playToClient），安全引用客户端类
                    com.dsh.cc.client.ClientRunState.syncFromServer(
                            payload.ids(), payload.active(), payload.score());
                }));
    }

    /** 把玩家当前状态推给其客户端 */
    public static void syncTo(ServerPlayer player, java.util.Collection<String> ids, boolean active) {
        if (player == null) return;
        try {
            PacketDistributor.sendToPlayer(player, ContractSyncPayload.of(ids, active));
        } catch (Throwable t) {
            ContingencyContract.LOG.warn("[CC] 发送同步包失败", t);
        }
    }
}
