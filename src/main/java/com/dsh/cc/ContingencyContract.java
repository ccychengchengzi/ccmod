package com.dsh.cc;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 危机合约 —— 主入口。
 * 阶段 1：只做核心逻辑 + 命令，界面在阶段 3。
 */
@Mod(ContingencyContract.MOD_ID)
public final class ContingencyContract {

    public static final String MOD_ID = "ccmod";
    public static final Logger LOG = LoggerFactory.getLogger("ContingencyContract");

    public ContingencyContract(IEventBus modBus, ModContainer container) {
        ContractRegistry.init();

        NeoForge.EVENT_BUS.addListener(this::onRegisterCommands);
        NeoForge.EVENT_BUS.addListener(PlayerEvents::onLogin);
        NeoForge.EVENT_BUS.addListener(PlayerEvents::onRespawn);
        NeoForge.EVENT_BUS.addListener(PlayerEvents::onClone);
        NeoForge.EVENT_BUS.addListener(PlayerEvents::onHurt);
        NeoForge.EVENT_BUS.addListener(PlayerEvents::onBreakSpeed);
        NeoForge.EVENT_BUS.addListener(PlayerEvents::onHeal);
        NeoForge.EVENT_BUS.addListener(PlayerEvents::onDeath);
        NeoForge.EVENT_BUS.addListener(MobEvents::onFinalizeSpawn);

        LOG.info("[危机合约] loaded with {} contracts", ContractRegistry.all().size());
    }

    private void onRegisterCommands(RegisterCommandsEvent event) {
        ContractCommand.register(event.getDispatcher());
    }
}
