package com.dsh.cc.network;

import com.dsh.cc.ContingencyContract;
import com.dsh.cc.ContractRegistry;
import com.dsh.cc.ContractRegistry.Contract;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * 服务端 → 客户端：同步当前生效词条 + 发育期剩余秒数。
 *
 * 为什么必须有它：
 *   RunManager.RUNS 是纯内存 Map，keyOf() 在客户端与服务端算出的 key 不同
 *   （客户端 p.level().getServer() 恒为 null，走 fallback 分支），
 *   所以客户端调用 RunManager.has()/multiplier() 永远读不到服务端选的词条。
 *
 * API（NeoForge 1.20.4，已对 1.20.4 分支源码核对）：
 *   - 实现 CustomPacketPayload：write(FriendlyByteBuf) + id()
 *   - 发送：PacketDistributor.PLAYER.with(player).send(payload)
 */
public record ContractSyncMessage(List<String> ids, boolean active, int score, int graceSeconds)
        implements CustomPacketPayload {

    public static final ResourceLocation ID =
            new ResourceLocation(ContingencyContract.MOD_ID, "contract_sync");

    /** 解码构造器（IPayloadRegistrar.play 需要 FriendlyByteBuf.Reader） */
    public ContractSyncMessage(FriendlyByteBuf buf) {
        this(readIds(buf), buf.readBoolean(), buf.readInt(), buf.readInt());
    }

    private static List<String> readIds(FriendlyByteBuf buf) {
        int n = buf.readInt();
        if (n < 0 || n > 512) n = 0;          // 防御异常数据
        List<String> list = new ArrayList<>(n);
        for (int i = 0; i < n; i++) list.add(buf.readUtf());
        return list;
    }

    @Override
    public void write(FriendlyByteBuf buf) {
        buf.writeInt(ids.size());
        for (String s : ids) buf.writeUtf(s);
        buf.writeBoolean(active);
        buf.writeInt(score);
        buf.writeInt(graceSeconds);
    }

    @Override
    public ResourceLocation id() {
        return ID;
    }

    // ======================= 构造 / 发送 =======================

    public static ContractSyncMessage of(Collection<String> ids, boolean active, int graceSeconds) {
        List<String> list = new ArrayList<>(ids);
        int sum = 0;
        for (String cid : list) {
            Contract c = ContractRegistry.byId(cid);
            if (c != null) sum += c.score();
        }
        return new ContractSyncMessage(list, active, sum, graceSeconds);
    }

    /** 推送给单个玩家 */
    public static void sendTo(ServerPlayer player, Collection<String> ids, boolean active, int graceSeconds) {
        if (player == null) return;
        try {
            PacketDistributor.PLAYER.with(player).send(of(ids, active, graceSeconds));
        } catch (Throwable t) {
            ContingencyContract.LOG.warn("[CC] 发送同步包失败", t);
        }
    }
}
