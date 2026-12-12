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

        // 突破原版属性上限（MAX_HEALTH 1024 等），失败会安静降级
        AttributeUncap.apply();

        // 网络通道注册（1.20.4：RegisterPayloadHandlerEvent 挂在 mod bus 上）
        modBus.addListener(com.dsh.cc.network.ContractNetwork::register);

        NeoForge.EVENT_BUS.addListener(this::onRegisterCommands);
        NeoForge.EVENT_BUS.addListener(PlayerEvents::onLogin);
        NeoForge.EVENT_BUS.addListener(PlayerEvents::onLogout);
        NeoForge.EVENT_BUS.addListener(PlayerEvents::onRespawn);
        NeoForge.EVENT_BUS.addListener(PlayerEvents::onClone);
        NeoForge.EVENT_BUS.addListener(PlayerEvents::onHurt);
        NeoForge.EVENT_BUS.addListener(PlayerEvents::onFall);
        NeoForge.EVENT_BUS.addListener(PlayerEvents::onFatigueAttack);
        NeoForge.EVENT_BUS.addListener(PlayerEvents::onMobHurt);
        NeoForge.EVENT_BUS.addListener(PlayerEvents::onAffixHurt);
        NeoForge.EVENT_BUS.addListener(PlayerEvents::onBreakSpeed);
        NeoForge.EVENT_BUS.addListener(PlayerEvents::onHeal);
        NeoForge.EVENT_BUS.addListener(PlayerEvents::onDeath);
        NeoForge.EVENT_BUS.addListener(MobEvents::onFinalizeSpawn);
        NeoForge.EVENT_BUS.addListener(MobTickUnified::onMobTick);
        NeoForge.EVENT_BUS.addListener(TickEvents::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(PlayerEvents::onDimensionChange);
        NeoForge.EVENT_BUS.addListener(PlayerEvents::onItemUse);
        NeoForge.EVENT_BUS.addListener(SealManager::onDimension);
        NeoForge.EVENT_BUS.addListener(SealManager::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(EndEvents::onDragonTick);
        NeoForge.EVENT_BUS.addListener(EndEvents::onDragonHeal);

        // 扩展词条
        NeoForge.EVENT_BUS.addListener(ExtendedEvents::onZombieSpawn);
        NeoForge.EVENT_BUS.addListener(ExtendedEvents::onArrowSpawn);
        NeoForge.EVENT_BUS.addListener(ExtendedEvents::onSkeletonTick);
        NeoForge.EVENT_BUS.addListener(ExtendedEvents::onShieldHurt);
        NeoForge.EVENT_BUS.addListener(ExtendedEvents::onDragonDeath);
        NeoForge.EVENT_BUS.addListener(ExtendedEvents::onWitherTick);
        NeoForge.EVENT_BUS.addListener(ExtendedEvents::onPendingTick);



        NeoForge.EVENT_BUS.addListener(GracePeriod::onLogin);
        NeoForge.EVENT_BUS.addListener(GracePeriod::onLogout);
        NeoForge.EVENT_BUS.addListener(GracePeriod::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(ToughEvents::onHurt);

        
        NeoForge.EVENT_BUS.addListener(EnvironmentEvents::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(EnvironmentEvents::onBlockBreak);
        NeoForge.EVENT_BUS.addListener(WearEvents::onBlockBreak);
        NeoForge.EVENT_BUS.addListener(WearEvents::onHurt);
        NeoForge.EVENT_BUS.addListener(AdaptEvents::onHurt);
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

            // 结算画面监听
            try {
                Class<?> rp = Class.forName("com.dsh.cc.client.ResultPainter");
                NeoForge.EVENT_BUS.register(rp);
                LOG.info("[\u5371\u673a\u5408\u7ea6] result painter registered");
            } catch (Throwable t) {
                LOG.warn("[\u5371\u673a\u5408\u7ea6] result painter unavailable: {}", t.toString());
            }

            // 迷雾/黑暗：客户端渲染距离
            try {
                Class<?> rd = Class.forName("com.dsh.cc.client.RenderDistanceCtl");
                NeoForge.EVENT_BUS.register(rd);
                LOG.info("[危机合约] render distance control registered");
            } catch (Throwable t) {
                LOG.warn("[危机合约] render distance unavailable: {}", t.toString());
            }

            // 进世界后把主菜单选的词条提交给服务端（否则服务端永远收不到）
            try {
                Class<?> sub = Class.forName("com.dsh.cc.client.ClientContractSubmitter");
                NeoForge.EVENT_BUS.register(sub);
                LOG.info("[危机合约] contract submitter registered");
            } catch (Throwable t) {
                LOG.warn("[危机合约] contract submitter unavailable: {}", t.toString());
            }

            // 在「创建新世界」界面加「合约」按钮
            try {
                Class<?> hook = Class.forName("com.dsh.cc.client.CreateWorldHook");
                NeoForge.EVENT_BUS.register(hook);
                LOG.info("[危机合约] create-world hook registered");
            } catch (Throwable t) {
                LOG.warn("[危机合约] create-world hook unavailable: {}", t.toString());
            }


        }

        LOG.info("[危机合约] loaded with {} contracts", ContractRegistry.all().size());
    }

    private void onRegisterCommands(RegisterCommandsEvent event) {
        ContractCommand.register(event.getDispatcher());
    }
}
