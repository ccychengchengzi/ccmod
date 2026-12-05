package com.dsh.cc.client;

import net.minecraft.client.Minecraft;

/**
 * 客户端入口。
 * 注意：这个类只在客户端加载，不要在服务端代码里直接引用。
 */
public final class ClientHooks {

    private ClientHooks() {}

    /**
     * 请求打开合约选择界面。
     * 不在这里直接 setScreen —— 交给 ClientEvents 的 tick 处理，
     * 这样能保证在渲染线程执行，鼠标状态正常。
     */
    public static void openContractScreen() {
        ClientEvents.requestOpen();
    }

    /** 当前是否运行在客户端（集成服务器也会返回 true） */
    public static boolean isClient() {
        return Minecraft.getInstance() != null;
    }
}
