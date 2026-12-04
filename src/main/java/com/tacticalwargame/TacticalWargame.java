package com.tacticalwargame;

import com.tacticalwargame.network.NetworkHandler;
import com.tacticalwargame.registry.ModItems;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(TacticalWargame.MOD_ID)
public class TacticalWargame {

    public static final String MOD_ID = "tactical_wargame";

    public TacticalWargame() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        ModItems.register(modBus);
        NetworkHandler.register();

        // MCEF 测试入口（只有 -Pmcef 构建才会把这个类打进 jar）。
        // 用反射调用，默认构建不含 MCEF 时静默跳过，不会产生硬依赖。
        try {
            Class.forName("com.tacticalwargame.client.mcef.McefTestEntry")
                    .getMethod("init")
                    .invoke(null);
        } catch (Throwable ignored) {
            // 未启用 MCEF：忽略
        }
    }
}
