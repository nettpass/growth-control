package com.growthcontrol.config;

import com.growthcontrol.core.Log;
import net.minecraft.server.MinecraftServer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;

/**
 * Следит за изменением {@code settings.toml} и перезагружает настройки.
 *
 * <p>Опрос выполняется раз в секунду во время серверного тика: это дёшево
 * (одно обращение к файловой системе) и не требует отдельного потока.
 *
 * <p>Дополнительно учитывается время последнего изменения файла, а не только
 * его размер, поэтому правка значения той же длины тоже замечается.
 */
public final class SettingsWatcher {

    /** Как часто проверять файл, в тиках (20 тиков = 1 секунда). */
    private static final int CHECK_INTERVAL_TICKS = 20;

    private static Path watchedPath;
    private static FileTime lastModified;
    private static long lastSize = -1;
    private static int countdown;
    private static volatile boolean autoReload = true;

    private SettingsWatcher() {}

    /** Задаёт, включена ли автоматическая перезагрузка (ключ {@code general.auto_reload}). */
    public static void setAutoReload(boolean value) {
        autoReload = value;
    }

    /** {@return true, если автоматическая перезагрузка включена} */
    public static boolean autoReload() {
        return autoReload;
    }

    /**
     * Начинает слежение за файлом.
     *
     * <p>Текущее состояние файла запоминается, чтобы не перезагружать настройки
     * сразу после запуска.
     *
     * @param path путь к {@code settings.toml}
     */
    public static void watch(Path path) {
        watchedPath = path;
        countdown = CHECK_INTERVAL_TICKS;
        remember();
    }

    /** Прекращает слежение. */
    public static void stop() {
        watchedPath = null;
        lastModified = null;
        lastSize = -1;
    }

    /**
     * Проверяет, не изменился ли файл, и при необходимости перезагружает настройки.
     *
     * <p>Вызывается каждый серверный тик.
     *
     * @param server сервер, нужен для сообщения операторам
     */
    public static void tick(MinecraftServer server) {
        if (watchedPath == null || !autoReload) {
            return;
        }
        if (--countdown > 0) {
            return;
        }
        countdown = CHECK_INTERVAL_TICKS;

        if (!Files.exists(watchedPath)) {
            return;
        }
        try {
            FileTime modified = Files.getLastModifiedTime(watchedPath);
            long size = Files.size(watchedPath);
            if (lastModified != null && modified.equals(lastModified) && size == lastSize) {
                return;
            }
            lastModified = modified;
            lastSize = size;
            // Небольшая пауза, чтобы редактор успел дописать файл целиком.
            Log.info("Обнаружено изменение settings.toml — перечитываю настройки.");
            com.growthcontrol.GrowthControl.reload();
            com.growthcontrol.GrowthControl.notifyOperators(server,
                    "Настройки Growth Control перезагружены автоматически.");
        } catch (IOException e) {
            Log.warn("Не удалось проверить settings.toml: " + e.getMessage());
        }
    }

    /** Запоминает текущее состояние файла. */
    public static void remember() {
        if (watchedPath == null || !Files.exists(watchedPath)) {
            return;
        }
        try {
            lastModified = Files.getLastModifiedTime(watchedPath);
            lastSize = Files.size(watchedPath);
        } catch (IOException e) {
            lastModified = null;
            lastSize = -1;
        }
    }
}