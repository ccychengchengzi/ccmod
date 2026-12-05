package com.dsh.cc.client;

import net.minecraft.client.Minecraft;

/**
 * 客户端入口。
 * 注意：这个类只在客户端加载，不要在服务端代码里直接引用。
 */
public final class ClientHooks {

    private ClientHooks() {}

    /** 打开合约选择界面（必须从客户端线程调用） */
    public static void openContractScreen() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof ContractScreen) return;
        mc.setScreen(new ContractScreen());
    }

    /** 当前是否运行在客户端（集成服务器也会返回 true） */
    public static boolean isClient() {
        return Minecraft.getInstance() != null;
    }
}
