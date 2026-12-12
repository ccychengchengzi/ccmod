package com.dsh.cc.network;

import com.dsh.cc.ContingencyContract;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlerEvent;
import net.neoforged.neoforge.network.handling.PlayPayloadContext;
import net.neoforged.neoforge.network.registration.IPayloadRegistrar;

/**
 * 网络注册（NeoForge 1.20.4 真实 API，已逐条对照 NeoForge 1.20.4 分支源码）。
 *
 * 1.20.4 的正确写法：
 *   - 事件：{@link RegisterPayloadHandlerEvent}（单数 Handler）
 *   - 注册器：{@link IPayloadRegistrar}
 *       play(ResourceLocation, FriendlyByteBuf.Reader<T>, IPlayPayloadHandler<T>)
 *   - 处理器接口 IPlayPayloadHandler<T>：handle(T payload, PlayPayloadContext context)
 *   - 主线程投递：context.workHandler().execute(Runnable)
 *
 * 错误别用（1.20.5+ 才有）：
 *   RegisterPayloadHandlersEvent / PayloadRegistrar / StreamCodec / ByteBufCodecs /
 *   CustomPacketPayload.Type / RegistryFriendlyByteBuf / context.enqueueWork
 */
public final class ContractNetwork {

    private ContractNetwork() {}

    @SubscribeEvent
    public static void register(RegisterPayloadHandlerEvent event) {
        IPayloadRegistrar registrar = event.registrar(ContingencyContract.MOD_ID)
                .versioned("1")
                .optional();

        // 只需服务端 → 客户端方向；单方向注册用 play(..., IPlayPayloadHandler)
        registrar.play(
                ContractSyncMessage.ID,
                ContractSyncMessage::new,
                ContractNetwork::handleSync);
    }

    /** 客户端处理：写入客户端镜像。此方法在客户端执行。 */
    private static void handleSync(ContractSyncMessage msg, PlayPayloadContext context) {
        context.workHandler().execute(() ->
                com.dsh.cc.client.ClientRunState.syncFromServer(msg.ids(), msg.active(), msg.score()));
    }
}
