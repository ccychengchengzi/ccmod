package com.dsh.cc.client;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;

/**
 * 客户端命令：/ccui 打开合约界面。
 * 通过主类手动注册到 NeoForge.EVENT_BUS。
 */
public final class ClientCommands {

    private ClientCommands() {}

    @SubscribeEvent
    public static void onRegisterClientCommands(RegisterClientCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> d = event.getDispatcher();
        d.register(Commands.literal("ccui").executes(ctx -> openUi()));
        d.register(Commands.literal("ccresult").executes(ctx -> openResult()));
    }

    /** /ccresult —— 预览结算画面 */
    private static int openResult() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) return 0;

        java.util.List<com.dsh.cc.ContractRegistry.Contract> list = new java.util.ArrayList<>();
        for (String id : com.dsh.cc.RunManager.get(mc.player).ids) {
            var c = com.dsh.cc.ContractRegistry.byId(id);
            if (c != null) list.add(c);
        }
        // 没选合约时用假的演示数据
        if (list.isEmpty()) {
            for (var c : com.dsh.cc.ContractRegistry.all()) {
                if (list.size() >= 12) break;
                list.add(c);
            }
        }
        mc.setScreen(new ResultScreen(list)
                .withFighters(ResultPainter.collectFighters(mc))
                .withStage(Math.max(1, com.dsh.cc.RunManager.get(mc.player).score() / 10)));
        return 1;
    }

    private static int openUi() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof ContractScreen) return 0;
        try {
            MouseGrabHelper.ensureGuiCursor(mc);
        } catch (Throwable ignored) {
        }
        mc.setScreen(new ContractScreen());
        return 1;
    }
}
