package com.dsh.cc;

import com.dsh.cc.ContractRegistry.Contract;
import com.dsh.cc.ContractRegistry.Effect;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

import java.util.List;

/**
 * /cc 命令。在服务端注册。
 *
 *   /cc list              列出全部合约
 *   /cc select <id...>    选择（空格分隔多个）
 *   /cc status            查看当前状态
 *   /cc clear             清空
 *   /cc debug             调试：查看属性修饰符 / 玩家数据（服务端生效核对用）
 */
public final class ContractCommand {

    private ContractCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("cc")
                .then(Commands.literal("list").executes(ctx -> list(ctx.getSource())))
                .then(Commands.literal("select")
                        .then(Commands.argument("ids", StringArgumentType.greedyString())
                                .suggests((ctx, builder) -> {
                                    for (Contract c : ContractRegistry.all()) builder.suggest(c.id());
                                    return builder.buildFuture();
                                })
                                .executes(ctx -> select(ctx.getSource(),
                                        StringArgumentType.getString(ctx, "ids")))))
                .then(Commands.literal("status").executes(ctx -> status(ctx.getSource())))
                .then(Commands.literal("debug").executes(ctx -> debug(ctx.getSource())))
                .then(Commands.literal("clear").executes(ctx -> {
                    RunManager.hardReset(ctx.getSource().getPlayerOrException());
                    ctx.getSource().sendSuccess(() -> Component.literal("§a合约已清空"), false);
                    return 1;
                }))
                .then(Commands.literal("start").executes(ctx -> {
                    Player pp;
                    try { pp = ctx.getSource().getPlayerOrException(); }
                    catch (Exception e) { ctx.getSource().sendFailure(Component.literal("§c需要玩家执行")); return 0; }
                    RunManager.Run rr = RunManager.get(pp);
                    rr.active = true;
                    ctx.getSource().sendSuccess(
                            () -> Component.literal("§6行动开始！风险分 " + rr.score()), false);
                    return 1;
                }))
                .then(Commands.literal("abandon").executes(ctx -> {
                    RunManager.Run run = RunManager.get(ctx.getSource().getPlayerOrException());
                    run.active = false;
                    ctx.getSource().sendSuccess(
                            () -> Component.literal("§e行动已放弃，风险分 " + run.score()), false);
                    return 1;
                })));
    }

    // ======================= list =======================

    private static int list(CommandSourceStack src) {
        StringBuilder sb = new StringBuilder("§6=== 合约 " + ContractRegistry.size() + " 条 ===\n");
        for (Contract c : ContractRegistry.all()) {
            String sign = c.score() >= 0 ? "+" : "";
            sb.append("§7").append(c.id()).append("§r ")
              .append(c.isSupport() ? "§a" : "§f").append(c.name()).append("§r §e")
              .append(sign).append(c.score()).append("\n");
        }
        src.sendSuccess(() -> Component.literal(sb.toString()), false);
        return 1;
    }

    // ======================= select =======================

    private static int select(CommandSourceStack src, String ids) {
        Player p;
        try {
            p = src.getPlayerOrException();
        } catch (Exception e) {
            src.sendFailure(Component.literal("§c需要玩家执行"));
            return 0;
        }

        int ok = 0;
        for (String id : ids.trim().split("\\s+")) {
            if (id.isEmpty()) continue;
            String err = RunManager.select(p, id);
            if (err == null) {
                ok++;
                final String msg = "§a✓ " + id;
                src.sendSuccess(() -> Component.literal(msg), false);
            } else {
                final String msg = "§c✗ " + err;
                src.sendSuccess(() -> Component.literal(msg), false);
            }
        }
        final int n = ok;
        final int score = RunManager.get(p).score();
        src.sendSuccess(() -> Component.literal(
                "§6已选 " + n + " 条，当前风险分 " + score), false);
        return ok;
    }

    // ======================= status =======================

    private static int status(CommandSourceStack src) {
        Player p;
        try {
            p = src.getPlayerOrException();
        } catch (Exception e) {
            src.sendFailure(Component.literal("§c需要玩家执行"));
            return 0;
        }
        RunManager.Run run = RunManager.get(p);

        StringBuilder sb = new StringBuilder();
        sb.append("§6=== 行动状态 ===\n");
        sb.append("§7进行中: §r").append(run.active ? "§a是" : "§c否").append("\n");
        sb.append("§7风险分: §e").append(run.score()).append("\n");
        sb.append("§7死亡数: §f").append(run.deaths).append("\n");
        sb.append("§7已选: §f").append(run.ids.size()).append(" 条\n");
        for (String id : run.ids) {
            Contract c = ContractRegistry.byId(id);
            if (c != null) sb.append("  §7- §r").append(c.name())
                    .append(" §e").append(c.score() >= 0 ? "+" : "").append(c.score()).append("\n");
        }

        // 关键属性
        sb.append("§6=== 属性 ===\n");
        sb.append("§7最大生命: §e").append(String.format("%.1f", p.getMaxHealth())).append("\n");
        sb.append("§7当前生命: §e").append(String.format("%.1f", p.getHealth())).append("\n");
        var atk = p.getAttribute(Attributes.ATTACK_DAMAGE);
        if (atk != null) sb.append("§7攻击力: §e")
                .append(String.format("%.1f", atk.getValue())).append("\n");
        var spd = p.getAttribute(Attributes.MOVEMENT_SPEED);
        if (spd != null) sb.append("§7移速: §e")
                .append(String.format("%.3f", spd.getValue())).append("\n");



        src.sendSuccess(() -> Component.literal(sb.toString()), false);
        return 1;
    }

    // ======================= debug =======================

    private static int debug(CommandSourceStack src) {
        Player p;
        try {
            p = src.getPlayerOrException();
        } catch (Exception e) {
            src.sendFailure(Component.literal("§c需要玩家执行"));
            return 0;
        }

        StringBuilder sb = new StringBuilder("§6=== 调试信息 ===\n");

        // 1. 玩家属性修饰符
        var hp = p.getAttribute(Attributes.MAX_HEALTH);
        if (hp != null) {
            sb.append("§7MAX_HEALTH 基础=")
              .append(String.format("%.1f", hp.getBaseValue()))
              .append(" 最终=").append(String.format("%.1f", hp.getValue())).append("\n");
            for (AttributeModifier m : hp.getModifiers()) {
                sb.append("   §8mod")
                  .append(" §e").append(m.getAmount())
                  .append(" §7").append(m.getOperation()).append("\n");
            }
        }

        var atk = p.getAttribute(Attributes.ATTACK_DAMAGE);
        if (atk != null) {
            sb.append("§7ATTACK_DAMAGE 基础=")
              .append(String.format("%.1f", atk.getBaseValue()))
              .append(" 最终=").append(String.format("%.1f", atk.getValue())).append("\n");
            for (AttributeModifier m : atk.getModifiers()) {
                sb.append("   §8mod")
                  .append(" §e").append(m.getAmount()).append("\n");
            }
        }

        var spd = p.getAttribute(Attributes.MOVEMENT_SPEED);
        if (spd != null) {
            sb.append("§7MOVEMENT_SPEED 基础=")
              .append(String.format("%.3f", spd.getBaseValue()))
              .append(" 最终=").append(String.format("%.3f", spd.getValue())).append("\n");
        }

        // 2. 已选 ID
        RunManager.Run run = RunManager.get(p);
        sb.append("§7已选ID: §f").append(String.join(",", run.ids)).append("\n");
        sb.append("§7总风险分: §e").append(run.score()).append("\n");

        // 3. 背包统计
        int bread = 0, torch = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            var st = p.getInventory().getItem(i);
            if (st.is(net.minecraft.world.item.Items.BREAD)) bread += st.getCount();
            if (st.is(net.minecraft.world.item.Items.TORCH)) torch += st.getCount();
        }
        sb.append("§7背包面包: §e").append(bread)
          .append(" §7火把: §e").append(torch).append("\n");

        // 4. 服务端/客户端
        sb.append("§7侧: §f").append(p.level().isClientSide() ? "客户端" : "服务端")
          .append(" §7维度: §f").append(p.level().dimension().location()).append("\n");

        src.sendSuccess(() -> Component.literal(sb.toString()), false);
        return 1;
    }
}
