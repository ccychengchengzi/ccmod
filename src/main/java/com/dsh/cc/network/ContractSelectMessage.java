package com.dsh.cc.network;

import com.dsh.cc.ContingencyContract;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * 客户端 → 服务端：把"创建世界前在主菜单选好的词条"提交给服务端。
 *
 * 为什么必须有它：
 *   PendingContracts 是纯内存静态列表，只在客户端进程里被写入；
 *   服务端进程里的那份永远是空的，所以 PlayerEvents.onLogin 里的
 *   PendingContracts.has() 永远为 false —— 词条从来没被应用到服务端。
 *   必须由客户端在进世界后主动推一次。
 */
public record ContractSelectMessage(List<String> ids) implements CustomPacketPayload {

    public static final ResourceLocation ID =
            new ResourceLocation(ContingencyContract.MOD_ID, "contract_select");

    public ContractSelectMessage(FriendlyByteBuf buf) {
        this(readIds(buf));
    }

    private static List<String> readIds(FriendlyByteBuf buf) {
        int n = buf.readInt();
        if (n < 0 || n > 512) n = 0;
        List<String> list = new ArrayList<>(n);
        for (int i = 0; i < n; i++) list.add(buf.readUtf());
        return list;
    }

    @Override
    public void write(FriendlyByteBuf buf) {
        buf.writeInt(ids.size());
        for (String s : ids) buf.writeUtf(s);
    }

    @Override
    public ResourceLocation id() {
        return ID;
    }

    /** 客户端：把选择提交给服务端。必须在客户端调用。 */
    public static void sendToServer(Collection<String> ids) {
        try {
            var conn = Minecraft.getInstance().getConnection();
            if (conn == null) return;
            conn.send(new net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket(
                    new ContractSelectMessage(new ArrayList<>(ids))));
        } catch (Throwable t) {
            ContingencyContract.LOG.warn("[CC] 提交词条失败", t);
        }
    }
}
