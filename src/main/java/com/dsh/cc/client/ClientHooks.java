package com.dsh.cc.client;

import net.minecraft.client.Minecraft;

/**
 * 客户端入口。
 */
public final class ClientHooks {

    private ClientHooks() {}

    /**
     * 打开合约选择界面。
     * 1.20.4 没有可靠的客户端 tick 事件，所以直接 setScreen，
     * 鼠标释放交给 ContractScreen.render() 首帧处理。
     */
    public static void openContractScreen() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof ContractScreen) return;
        mc.setScreen(new ContractScreen());
    }

    /** 当前是否运行在客户端 */
    public static boolean isClient() {
        return Minecraft.getInstance() != null;
    }
}
