package com.growthcontrol.config;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.growthcontrol.core.Log;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Чтение TOML-файлов конфигурации.
 *
 * <p>Используется NightConfig (TOML 1.0), который уже поставляется вместе с NeoForge,
 * поэтому дополнительные зависимости не нужны.
 *
 * <p>Разбор намеренно устойчив к ошибкам: если файл повреждён, это логируется,
 * а игра продолжает работать с настройками по умолчанию.
 */
public final class TomlLoader {
    private TomlLoader() {}

    /** Результат разбора одного файла. */
    public record Parsed(CommentedConfig config, String error) {
        public boolean ok() {
            return config != null;
        }
    }

    /**
     * Читает TOML-файл целиком.
     *
     * @param path путь к файлу
     * @return разобранный конфиг либо объект с описанием ошибки
     */
    public static Parsed load(Path path) {
        if (!Files.exists(path)) {
            return new Parsed(null, "файл не найден");
        }
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            CommentedConfig config = new com.electronwill.nightconfig.toml.TomlParser().parse(reader);
            return new Parsed(config, null);
        } catch (IOException e) {
            return new Parsed(null, "ошибка чтения: " + e.getMessage());
        } catch (Exception e) {
            return new Parsed(null, "ошибка разбора TOML: " + e.getMessage());
        }
    }

    /**
     * Создаёт новый файл с содержимым по умолчанию, если он отсутствует.
     *
     * @param path    путь к файлу
     * @param content содержимое по умолчанию
     */
    public static void createIfMissing(Path path, String content) {
        if (Files.exists(path)) {
            return;
        }
        try {
            Path parent = path.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(path, content, StandardCharsets.UTF_8);
        } catch (IOException e) {
            Log.warn("Не удалось создать файл конфигурации " + path.getFileName() + ": " + e.getMessage());
        }
    }

    // ---------------------------------------------------------------------
    // Помощники для безопасного чтения значений
    // ---------------------------------------------------------------------

    /** {@return значение по пути или {@code null}} */
    public static Object get(UnmodifiableConfig config, String path) {
        try {
            return config.get(path);
        } catch (Exception e) {
            return null;
        }
    }

    /** {@return значение как {@code double} либо {@code def}} */
    public static double getDouble(UnmodifiableConfig config, String path, double def) {
        Object value = get(config, path);
        if (value instanceof Number number) {
            double result = number.doubleValue();
            return Double.isFinite(result) ? result : def;
        }
        if (value instanceof String text) {
            try {
                double result = Double.parseDouble(text.trim().replace(',', '.'));
                return Double.isFinite(result) ? result : def;
            } catch (NumberFormatException ignored) {
                return def;
            }
        }
        return def;
    }

    /** {@return значение как {@code int} либо {@code def}} */
    public static int getInt(UnmodifiableConfig config, String path, int def) {
        Object value = get(config, path);
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value instanceof String text) {
            try {
                return (int) Double.parseDouble(text.trim().replace(',', '.'));
            } catch (NumberFormatException ignored) {
                return def;
            }
        }
        return def;
    }

    /** {@return значение как {@code boolean} либо {@code def}} */
    public static boolean getBoolean(UnmodifiableConfig config, String path, boolean def) {
        Object value = get(config, path);
        if (value instanceof Boolean bool) {
            return bool;
        }
        if (value instanceof String text) {
            String normalized = text.trim().toLowerCase(Locale.ROOT);
            if (normalized.equals("true") || normalized.equals("1") || normalized.equals("yes")) {
                return true;
            }
            if (normalized.equals("false") || normalized.equals("0") || normalized.equals("no")) {
                return false;
            }
        }
        return def;
    }

    /** {@return значение как строка либо {@code def}} */
    public static String getString(UnmodifiableConfig config, String path, String def) {
        Object value = get(config, path);
        return value instanceof String text ? text : def;
    }

    /** {@return список строк; одиночная строка трактуется как список из одного элемента} */
    public static List<String> getStringList(UnmodifiableConfig config, String path) {
        Object value = get(config, path);
        List<String> result = new ArrayList<>();
        if (value instanceof List<?> list) {
            for (Object element : list) {
                if (element instanceof String text) {
                    result.add(text);
                } else if (element != null) {
                    result.add(String.valueOf(element));
                }
            }
        } else if (value instanceof String text) {
            for (String part : text.split(",")) {
                if (!part.isBlank()) {
                    result.add(part.trim());
                }
            }
        }
        return result;
    }

    /**
     * Возвращает вложенные таблицы по указанному пути.
     *
     * <p>Используется для секций вида {@code [growth.plants."minecraft:wheat"]} и
     * {@code [growth.by_mod.minecraft]} — ключ-звёздочка обязан остаться строкой.
     */
    public static List<Map.Entry<String, CommentedConfig>> getTables(UnmodifiableConfig config, String path) {
        List<Map.Entry<String, CommentedConfig>> result = new ArrayList<>();
        Object value = get(config, path);
        if (!(value instanceof CommentedConfig commented)) {
            return result;
        }
        for (Map.Entry<String, Object> entry : commented.valueMap().entrySet()) {
            if (entry.getValue() instanceof CommentedConfig child) {
                result.add(Map.entry(entry.getKey(), child));
            }
        }
        return result;
    }

    /** Возвращает таблицу по пути или {@code null}. */
    public static CommentedConfig getTable(UnmodifiableConfig config, String path) {
        Object value = get(config, path);
        return value instanceof CommentedConfig commented ? commented : null;
    }

    /** {@return набор ключей таблицы} */
    public static List<String> keysOf(UnmodifiableConfig config) {
        return new ArrayList<>(config.valueMap().keySet());
    }
}