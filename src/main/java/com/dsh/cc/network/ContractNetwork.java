package com.dsh.cc.network;

import com.dsh.cc.ContingencyContract;
import com.dsh.cc.GracePeriod;
import com.dsh.cc.MobEvents;
import com.dsh.cc.RunManager;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlerEvent;
import net.neoforged.neoforge.network.handling.PlayPayloadContext;
import net.neoforged.neoforge.network.registration.IPayloadRegistrar;

/**
 * 网络注册（NeoForge 1.20.4，已对照 1.20.4 分支源码核对）。
 *
 * 两个方向：
 *   1) 服务端 → 客户端  ContractSyncMessage    ：把"当前生效的词条"推给客户端 UI
 *   2) 客户端 → 服务端  ContractSelectMessage  ：把主菜单选的词条交给服务端应用
 *
 * 1.20.4 的 API：
 *   - 事件：RegisterPayloadHandlerEvent（单数 Handler）
 *   - 注册器：IPayloadRegistrar.play(id, FriendlyByteBuf.Reader, IPlayPayloadHandler)
 *   - 处理器：handle(T payload, PlayPayloadContext context)
 *   - 主线程投递：context.workHandler().execute(Runnable)
 *
 * 不要用（1.20.5+ 才有）：RegisterPayloadHandlersEvent / PayloadRegistrar / StreamCodec /
 *   ByteBufCodecs / CustomPacketPayload.Type / RegistryFriendlyByteBuf / context.enqueueWork
 */
public final class ContractNetwork {

    private ContractNetwork() {}

    @SubscribeEvent
    public static void register(RegisterPayloadHandlerEvent event) {
        IPayloadRegistrar registrar = event.registrar(ContingencyContract.MOD_ID)
                .versioned("1")
                .optional();

        // 服务端 → 客户端
        registrar.play(ContractSyncMessage.ID, ContractSyncMessage::new, ContractNetwork::handleSync);

        // 客户端 → 服务端
        registrar.play(ContractSelectMessage.ID, ContractSelectMessage::new, ContractNetwork::handleSelect);
    }

    /** 客户端处理：写入客户端镜像 */
    private static void handleSync(ContractSyncMessage msg, PlayPayloadContext context) {
        context.workHandler().execute(() -> {
            com.dsh.cc.client.ClientRunState.syncFromServer(msg.ids(), msg.active(), msg.score());
            com.dsh.cc.client.ClientRunState.setGrace(msg.graceSeconds() > 0);
        });
    }

    /**
     * 服务端处理：应用玩家在创建世界前选的词条。
     *
     * 这一步是关键：PendingContracts 只是客户端静态列表，
     * 服务端进程里没有它，必须由客户端显式提交。
     */
    private static void handleSelect(ContractSelectMessage msg, PlayPayloadContext context) {
        context.workHandler().execute(() -> {
            try {
                var playerOpt = context.player();
                if (playerOpt.isEmpty()) return;
                if (!(playerOpt.get() instanceof ServerPlayer sp)) return;

                // 只接受一次：已有词条就不再覆盖，避免重连时重置进度
                RunManager.Run existing = RunManager.get(sp);
                if (!existing.ids.isEmpty()) {
                    // 已应用过：直接回推现状，让客户端 UI 同步
                    RunManager.syncToClient(sp);
                    return;
                }

                if (msg.ids().isEmpty()) return;

                RunManager.clear(sp);
                for (String id : msg.ids()) {
                    RunManager.select(sp, id);
                }

                // 发育期：进场后先给 120 秒
                GracePeriod.start(sp);
                RunManager.Run run = RunManager.get(sp);
                run.active = true;

                // 已存在的怪按新词条重算
                MobEvents.invalidateAll(sp);

                // 把结果推回客户端（UI 才有数据）
                RunManager.syncToClient(sp);

                sp.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                        "\u00a7e[\u5371\u673a\u5408\u7ea6] \u5df2\u5e94\u7528 " + run.ids.size()
                                + " \u6761\u5408\u7ea6\uff0c\u53d1\u80b2\u671f "
                                + GracePeriod.GRACE_SECONDS + " \u79d2"));
            } catch (Throwable t) {
                ContingencyContract.LOG.warn("[CC] 应用客户端词条失败", t);
            }
        });
    }
}
