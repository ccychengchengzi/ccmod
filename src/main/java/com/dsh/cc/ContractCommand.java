package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Contract;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.loading.FMLEnvironment;

import java.util.ArrayList;
import java.util.List;

public final class ContractCommand {

    private ContractCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("cc")
                .then(Commands.literal("list").executes(ctx -> list(ctx.getSource())))
                .then(Commands.literal("ui").executes(ctx -> openUi(ctx.getSource())))
                .then(Commands.literal("select")
                        .then(Commands.argument("ids", StringArgumentType.greedyString())
                                .suggests((ctx, builder) -> {
                                    for (Contract c : ContractRegistry.all()) builder.suggest(c.id());
                                    return builder.buildFuture();
                                })
                                .executes(ctx -> select(ctx.getSource(), StringArgumentType.getString(ctx, "ids")))))
                .then(Commands.literal("status").executes(ctx -> status(ctx.getSource())))
                .then(Commands.literal("clear").executes(ctx -> {
                    RunManager.clear(ctx.getSource().getPlayerOrException());
                    ctx.getSource().sendSuccess(() -> Component.literal("Contracts cleared"), false);
                    return 1;
                }))
                .then(Commands.literal("abandon").executes(ctx -> {
                    RunManager.Run run = RunManager.get(ctx.getSource().getPlayerOrException());
                    run.active = false;
                    ctx.getSource().sendSuccess(
                            () -> Component.literal("Run abandoned, score " + run.score()), false);
                    return 1;
                })));
    }

    /** /cc ui：只在客户端有效，通过反射避免服务端加载客户端类 */
    private static int openUi(CommandSourceStack src) {
        var player = src.getPlayer();
        if (player == null) {
            src.sendFailure(Component.literal("Must be run by a player"));
            return 0;
        }
        if (FMLEnvironment.dist != net.neoforged.api.distmarker.Dist.CLIENT) {
            src.sendFailure(Component.literal("This command only works on the client"));
            return 0;
        }
        try {
            Class<?> hooks = Class.forName("com.dsh.cc.client.ClientHooks");
            var m = hooks.getMethod("openContractScreen");
            m.invoke(null);
            return 1;
        } catch (Throwable t) {
            src.sendFailure(Component.literal("Failed to open UI: " + t.getMessage()));
            return 0;
        }
    }

    private static int list(CommandSourceStack src) {
        StringBuilder sb = new StringBuilder("Available contracts:\n");
        for (Contract c : ContractRegistry.all()) {
            sb.append("  ").append(c.id()).append("  ").append(c.name())
              .append("  ").append(c.score()).append(" pts\n");
        }
        src.sendSuccess(() -> Component.literal(sb.toString()), false);
        return 1;
    }

    private static int select(CommandSourceStack src, String raw) {
        var player = src.getPlayer();
        if (player == null) {
            src.sendFailure(Component.literal("Must be run by a player"));
            return 0;
        }
        List<String> errors = new ArrayList<>();
        for (String id : raw.trim().split("\\s+")) {
            if (id.isEmpty()) continue;
            String err = RunManager.select(player, id);
            if (err != null) errors.add(err);
        }
        RunManager.Run run = RunManager.get(player);
        src.sendSuccess(() -> Component.literal(
                "Selected " + run.ids.size() + " contracts, risk score " + run.score()), false);
        for (String e : errors) src.sendFailure(Component.literal(e));
        return 1;
    }

    private static int status(CommandSourceStack src) {
        var player = src.getPlayer();
        if (player == null) return 0;
        RunManager.Run run = RunManager.get(player);
        StringBuilder sb = new StringBuilder("Run: ")
                .append(run.active ? "active" : "inactive")
                .append("  score ").append(run.score())
                .append("  deaths ").append(run.deaths).append("\n");
        for (String id : run.ids) {
            Contract c = ContractRegistry.byId(id);
            if (c != null) sb.append("  - ").append(c.name()).append(" (").append(c.score()).append(")\n");
        }
        src.sendSuccess(() -> Component.literal(sb.toString()), false);
        return 1;
    }
}
