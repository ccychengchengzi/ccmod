package com.dsh.cc.network;

import com.dsh.cc.ContingencyContract;
import com.dsh.cc.ContractRegistry;
import com.dsh.cc.ContractRegistry.Contract;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.NetworkRegistry;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.simple.SimpleChannel;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * 网络层（NeoForge 1.20.4 的 SimpleChannel 体系）。
 *
 * 为什么必须有它：
 *   RunManager.RUNS 是纯内存 Map，keyOf() 在客户端与服务端算出的 key 不同
 *   （客户端 p.level().getServer() 恒为 null，走 fallback 分支），
 *   所以客户端调用 RunManager.has()/multiplier() 永远读不到服务端选的词条。
 *   服务端必须在每次词条变化时把 id 列表推给客户端。
 *
 * 注意：1.20.4 没有 CustomPacketPayload / StreamCodec / ByteBufCodecs，
 *       那些是 1.20.5+ 的 API，不要用。
 */
public final class ContractNetwork {

    private static final String PROTOCOL = "1";

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(ContingencyContract.MOD_ID, "main"),
            () -> PROTOCOL,
            PROTOCOL::equals,
            PROTOCOL::equals);

    private static int id = 0;

    private ContractNetwork() {}

    /** 在 mod 构造里调用一次 */
    public static void register() {
        CHANNEL.registerMessage(id++,
                ContractSyncMessage.class,
                ContractSyncMessage::encode,
                ContractSyncMessage::decode,
                ContractSyncMessage::handle);
    }

    /** 把玩家当前状态推给其客户端 */
    public static void syncTo(ServerPlayer player, Collection<String> ids, boolean active) {
        if (player == null) return;
        try {
            int score = 0;
            for (String cid : ids) {
                Contract c = ContractRegistry.byId(cid);
                if (c != null) score += c.score();
            }
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                    new ContractSyncMessage(new ArrayList<>(ids), active, score));
        } catch (Throwable t) {
            ContingencyContract.LOG.warn("[CC] 发送同步包失败", t);
        }
    }

    // ======================= 消息体 =======================

    public static final class ContractSyncMessage {
        public final List<String> ids;
        public final boolean active;
        public final int score;

        public ContractSyncMessage(List<String> ids, boolean active, int score) {
            this.ids = ids;
            this.active = active;
            this.score = score;
        }

        public static void encode(ContractSyncMessage msg, FriendlyByteBuf buf) {
            buf.writeInt(msg.ids.size());
            for (String s : msg.ids) buf.writeUtf(s);
            buf.writeBoolean(msg.active);
            buf.writeInt(msg.score);
        }

        public static ContractSyncMessage decode(FriendlyByteBuf buf) {
            int n = buf.readInt();
            List<String> list = new ArrayList<>(Math.max(0, n));
            for (int i = 0; i < n; i++) list.add(buf.readUtf());
            boolean active = buf.readBoolean();
            int score = buf.readInt();
            return new ContractSyncMessage(list, active, score);
        }

        public static void handle(ContractSyncMessage msg,
                                  java.util.function.Supplier<net.neoforged.neoforge.network.NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                // 客户端处理器：写入客户端镜像
                com.dsh.cc.client.ClientRunState.syncFromServer(msg.ids, msg.active, msg.score);
            });
            ctx.get().setPacketHandled(true);
        }
    }
}
