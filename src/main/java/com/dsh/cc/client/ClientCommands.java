package com.dsh.cc.client;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;

/**
 * 客户端命令：/ccui 打开合约界面。
 * 用 @EventBusSubscriber 自动注册，避免主类手动挂载。
 */
@EventBusSubscriber(modid = "ccmod", value = Dist.CLIENT)
public final class ClientCommands {

    private ClientCommands() {}

    @SubscribeEvent
    public static void onRegisterClientCommands(RegisterClientCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> d = event.getDispatcher();
        d.register(Commands.literal("ccui").executes(ctx -> openUi()));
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
