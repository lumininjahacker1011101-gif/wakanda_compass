package com.wakandacompass;

import com.mojang.logging.LogUtils;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;

/**
 * Wakanda Compass: complemento (somente logica) para o item kubejs:wakanda_compass.
 * Nao registra itens nem blocos.
 */
@Mod(WakandaCompassMod.MOD_ID)
public class WakandaCompassMod {
    public static final String MOD_ID = "wakandacompass";
    public static final Logger LOGGER = LogUtils.getLogger();

    public WakandaCompassMod() {
        MinecraftForge.EVENT_BUS.register(ModEvents.class);
    }
}
