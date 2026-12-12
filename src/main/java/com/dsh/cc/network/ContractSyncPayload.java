package com.dsh.cc.network;

import com.dsh.cc.ContractRegistry;
import com.dsh.cc.ContractRegistry.Contract;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * 服务端 → 客户端：同步当前玩家已选的词条。
 *
 * 为什么必须有这个包：
 *   RunManager 的 RUNS 是纯内存 Map，keyOf() 在客户端与服务端算出的 key 不同
 *   （客户端 p.level().getServer() 恒为 null），导致客户端永远读不到服务端的选择。
 *   所以服务端必须在每次词条变化时把 id 列表推给客户端。
 */
public record ContractSyncPayload(List<String> ids, boolean active, int score)
        implements CustomPacketPayload {

    public static final Type<ContractSyncPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("ccmod", "contract_sync"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ContractSyncPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.collection(ArrayList::new, ByteBufCodecs.STRING_UTF8), ContractSyncPayload::ids,
                    ByteBufCodecs.BOOL, ContractSyncPayload::active,
                    ByteBufCodecs.VAR_INT, ContractSyncPayload::score,
                    ContractSyncPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /** 从服务端状态构造 */
    public static ContractSyncPayload of(java.util.Collection<String> ids, boolean active) {
        List<String> list = new ArrayList<>(ids);
        int score = 0;
        for (String id : list) {
            Contract c = ContractRegistry.byId(id);
            if (c != null) score += c.score();
        }
        return new ContractSyncPayload(list, active, score);
    }
}
