package com.growthcontrol;

import com.growthcontrol.command.GrowthCommand;
import com.growthcontrol.config.AnimalGrowthConfigManager;
import com.growthcontrol.config.ConfigGenerator;
import com.growthcontrol.config.PlantGrowthConfigManager;
import com.growthcontrol.config.SettingsWatcher;
import com.growthcontrol.config.TomlLoader;
import com.growthcontrol.handler.BonemealHandler;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.nio.file.Path;

/**
 * Growth Control — детальная настройка скорости роста растений и животных.
 *
 * <p>Все настройки хранятся в одном файле {@code config/growthcontrol/settings.toml}.
 * Файл создаётся один раз и никогда не перезаписывается модом, поэтому изменения
 * сохраняются навсегда. При сохранении файла настройки перечитываются
 * автоматически, без перезапуска игры.
 *
 * <p>Возможности:
 * <ul>
 *   <li>скорость роста любых растений — ванильных и модовых;</li>
 *   <li>эффективность костной муки;</li>
 *   <li>скорость взросления детёнышей и паузы после размножения;</li>
 *   <li>частота появления яиц у кур;</li>
 *   <li>правила для отдельных объектов, для целых модов и общее значение по умолчанию.</li>
 * </ul>
 */
@Mod(GrowthControl.MOD_ID)
public class GrowthControl {
    public static final String MOD_ID = "growthcontrol";

    /** Путь к основному файлу настроек. */
    private static Path settingsPath;
    private static boolean notifyReload = true;

    public GrowthControl(IEventBus modBus) {
        modBus.addListener(this::onCommonSetup);
        NeoForge.EVENT_BUS.register(this);
        NeoForge.EVENT_BUS.register(BonemealHandler.INSTANCE);
    }

    private void onCommonSetup(net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            Path configDir = FMLPaths.CONFIGDIR.get();
            init(configDir);
        });
    }

    /** Создаёт файлы и загружает настройки. */
    private static void init(Path configDir) {
        ConfigGenerator.ensureFiles(configDir);
        settingsPath = configDir.resolve(PlantGrowthConfigManager.DIRECTORY)
                .resolve(ConfigGenerator.SETTINGS);
        loadSettings();
        SettingsWatcher.watch(settingsPath);
        reloadSettingsWatcherOptions();
    }

    /** Перечитывает настройки из файла. */
    private static void loadSettings() {
        if (settingsPath == null) {
            return;
        }
        PlantGrowthConfigManager.load(settingsPath);
        AnimalGrowthConfigManager.load(settingsPath);
    }

    /** Читает служебные ключи, влияющие на поведение самого мода. */
    private static void reloadSettingsWatcherOptions() {
        if (settingsPath == null) {
            return;
        }
        TomlLoader.Parsed parsed = TomlLoader.load(settingsPath);
        if (!parsed.ok()) {
            return;
        }
        SettingsWatcher.setAutoReload(
                TomlLoader.getBoolean(parsed.config(), "general.auto_reload", true));
        notifyReload = TomlLoader.getBoolean(parsed.config(), "general.notify_reload", true);
    }

    /**
     * Публичная перезагрузка настроек.
     *
     * <p>Используется командой {@code /growthcontrol reload} и наблюдателем файла.
     */
    public static void reload() {
        if (settingsPath == null) {
            Path configDir = FMLPaths.CONFIGDIR.get();
            init(configDir);
            return;
        }
        loadSettings();
        reloadSettingsWatcherOptions();
        // После собственной перезагрузки запоминаем состояние файла,
        // чтобы наблюдатель не запустил повторную загрузку.
        SettingsWatcher.remember();
    }

    /** {@return путь к файлу настроек} */
    public static Path settingsPath() {
        return settingsPath;
    }

    /** Отправляет сообщение всем операторам, если уведомления включены. */
    public static void notifyOperators(MinecraftServer server, String message) {
        if (!notifyReload || server == null) {
            return;
        }
        Component component = Component.literal("[Growth Control] " + message);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (server.getPlayerList().isOp(player.getGameProfile())) {
                player.sendSystemMessage(component);
            }
        }
    }

    @SubscribeEvent
    public void onServerStarted(ServerStartedEvent event) {
        if (settingsPath == null) {
            init(FMLPaths.CONFIGDIR.get());
        } else {
            loadSettings();
            SettingsWatcher.watch(settingsPath);
        }
    }

    @SubscribeEvent
    public void onServerTick(ServerTickEvent.Post event) {
        SettingsWatcher.tick(event.getServer());
    }

    @SubscribeEvent
    public void onServerStopping(ServerStoppingEvent event) {
        SettingsWatcher.stop();
        PlantGrowthConfigManager.reset();
        AnimalGrowthConfigManager.reset();
    }

    @SubscribeEvent
    public void onRegisterCommands(RegisterCommandsEvent event) {
        GrowthCommand.register(event.getDispatcher());
    }
}