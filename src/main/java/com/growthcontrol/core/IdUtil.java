package com.growthcontrol.core;

import net.minecraft.resources.ResourceLocation;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Утилиты для разбора идентификаторов ресурсов из конфига.
 *
 * <p>Поддерживаются формы:
 * <ul>
 *   <li>{@code "minecraft:wheat"} — точный идентификатор;</li>
 *   <li>{@code "minecraft:*"} — всё пространство имён;</li>
 *   <li>{@code "wheat"} — краткая запись {@code minecraft:wheat}.</li>
 * </ul>
 */
public final class IdUtil {
    /** Допустимые символы ключа: буквы, цифры, подчёркивание, дефис, точка, слэш, звёздочка, двоеточие. */
    private static final Pattern VALID = Pattern.compile("[a-z0-9_.\\-/*:]+");

    private IdUtil() {}

    /**
     * Разбирает ключ конфига в идентификатор.
     *
     * @param raw ключ из конфига
     * @return нормализованный идентификатор либо {@code null}, если ключ некорректен
     */
    public static ResourceLocation parse(String raw) {
        String key = normalize(raw);
        if (key == null) {
            return null;
        }
        if (!key.contains(":")) {
            key = "minecraft:" + key;
        }
        ResourceLocation id = ResourceLocation.tryParse(key);
        if (id == null) {
            Log.warn("Некорректный идентификатор в конфиге: \"" + raw + "\" — запись пропущена.");
        }
        return id;
    }

    /**
     * Приводит ключ к нижнему регистру и убирает типичные артефакты TOML
     * (пробелы, кавычки, квадратные скобки вокруг значения).
     *
     * @return нормализованная строка либо {@code null}, если ключ пуст или содержит
     *         недопустимые символы
     */
    public static String normalize(String raw) {
        if (raw == null) {
            return null;
        }
        String key = raw.trim().toLowerCase(Locale.ROOT);
        if (key.length() >= 2 && key.startsWith("\"") && key.endsWith("\"")) {
            key = key.substring(1, key.length() - 1).trim();
        }
        if (key.length() >= 2 && key.startsWith("'") && key.endsWith("'")) {
            key = key.substring(1, key.length() - 1).trim();
        }
        while (key.startsWith("[")) {
            key = key.substring(1).trim();
        }
        while (key.endsWith("]")) {
            key = key.substring(0, key.length() - 1).trim();
        }
        if (key.isEmpty() || !VALID.matcher(key).matches()) {
            return null;
        }
        return key;
    }

    /**
     * {@return пространство имён для ключа-шаблона {@code ns:*}, иначе {@code null}}
     */
    public static String namespaceOfWildcard(String raw) {
        String key = normalize(raw);
        if (key == null || !key.endsWith(":*")) {
            return null;
        }
        String namespace = key.substring(0, key.length() - 2);
        return namespace.isEmpty() ? null : namespace;
    }

    /** {@return пространство имён идентификатора} */
    public static String namespace(ResourceLocation id) {
        return id.getNamespace();
    }

    /** {@return строка вида {@code namespace:path}} */
    public static String full(ResourceLocation id) {
        return id.getNamespace() + ":" + id.getPath();
    }
}