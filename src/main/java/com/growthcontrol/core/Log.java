package com.growthcontrol.core;

import com.growthcontrol.GrowthControl;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;

/** Единая точка журналирования с префиксом мода. */
public final class Log {
    private static final Logger LOGGER = LogUtils.getLogger();

    private Log() {}

    public static void info(String message) {
        LOGGER.info("[{}] {}", GrowthControl.MOD_ID, message);
    }

    public static void warn(String message) {
        LOGGER.warn("[{}] {}", GrowthControl.MOD_ID, message);
    }

    public static void error(String message, Throwable throwable) {
        LOGGER.error("[{}] {}", GrowthControl.MOD_ID, message, throwable);
    }
}