package com.dsh.cc;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 危机合约 —— 主入口。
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
        NeoForge.EVENT_BUS.addListener(TickEvents::onMobTick);
        NeoForge.EVENT_BUS.addListener(TickEvents::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(PlayerEvents::onDimensionChange);
        NeoForge.EVENT_BUS.addListener(PlayerEvents::onItemUse);
        NeoForge.EVENT_BUS.addListener(SealManager::onDimension);
        NeoForge.EVENT_BUS.addListener(SealManager::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(EndEvents::onDragonTick);
        NeoForge.EVENT_BUS.addListener(HunterEvents::onMobTick);
        NeoForge.EVENT_BUS.addListener(BreakerEvents::onMobTick);
        NeoForge.EVENT_BUS.addListener(AngerEvents::onMobTick);
        
        NeoForge.EVENT_BUS.addListener(EnvironmentEvents::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(EnvironmentEvents::onBlockBreak);
        NeoForge.EVENT_BUS.addListener(WearEvents::onBlockBreak);
        NeoForge.EVENT_BUS.addListener(WearEvents::onHurt);
        NeoForge.EVENT_BUS.addListener(AdaptEvents::onHurt);
        NeoForge.EVENT_BUS.addListener(AdaptEvents::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(EnvironmentEvents::onRightClickBlock);

        // 客户端命令：反射挂载，避免服务端加载客户端类
        if (FMLEnvironment.dist.isClient()) {
            try {
                Class<?> cls = Class.forName("com.dsh.cc.client.ClientCommands");
                NeoForge.EVENT_BUS.register(cls);
                LOG.info("[危机合约] client commands registered");
            } catch (Throwable t) {
                LOG.warn("[危机合约] client commands unavailable: {}", t.toString());
            }

            // 渲染距离（迷雾/黑暗）：类里依赖 ClientTickEvent，可能不存在 → 用反射安全加载
            try {
                Class<?> rcls = Class.forName("com.dsh.cc.client.RenderDistance");
                NeoForge.EVENT_BUS.register(rcls);
                LOG.info("[危机合约] render distance hook registered");
            } catch (Throwable t) {
                LOG.warn("[危机合约] render distance unavailable: {}", t.toString());
            }
        }

        LOG.info("[危机合约] loaded with {} contracts", ContractRegistry.all().size());
    }

    private void onRegisterCommands(RegisterCommandsEvent event) {
        ContractCommand.register(event.getDispatcher());
    }
}
