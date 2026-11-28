package com.growthcontrol.config;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.growthcontrol.core.GrowthRule;
import com.growthcontrol.core.IdUtil;
import com.growthcontrol.core.Log;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/**
 * Общие помощники для чтения {@code settings.toml}.
 *
 * <p>Оба менеджера (растения и животные) читают один и тот же файл,
 * поэтому разбор общих разделов вынесен сюда.
 */
final class SettingsSupport {

    private SettingsSupport() {}

    /** {@return true, если файл существует} */
    static boolean exists(Path path) {
        return Files.exists(path);
    }

    /**
     * Читает секцию {@code [general]} и возвращает значение по ключу.
     *
     * @param config разобранный конфиг
     * @param key    имя ключа в секции {@code general}
     * @param def    значение по умолчанию
     */
    static boolean generalBool(UnmodifiableConfig config, String key, boolean def) {
        return TomlLoader.getBoolean(config, "general." + key, def);
    }

    /**
     * Разбирает правило скорости из секции по паре ключей «скорость» и «вероятность».
     *
     * @param section  секция правила
     * @param speedKey имя ключа скорости
     * @param chanceKey имя ключа вероятности (может быть {@code null})
     * @param where    описание места для сообщений об ошибках
     * @return правило либо {@code null}, если ни один ключ не задан
     */
    static GrowthRule parseGrowth(UnmodifiableConfig section, String speedKey, String chanceKey, String where) {
        if (chanceKey != null) {
            double chance = TomlLoader.getDouble(section, chanceKey, Double.NaN);
            if (!Double.isNaN(chance)) {
                if (chance > 1.0) {
                    Log.warn(where + ": " + chanceKey + " = " + chance
                            + " больше 1, ограничено единицей. Для ускорения используйте " + speedKey + ".");
                }
                return GrowthRule.ofChance(chance);
            }
        }
        double speed = TomlLoader.getDouble(section, speedKey, Double.NaN);
        if (!Double.isNaN(speed)) {
            if (!Double.isFinite(speed) || speed < 0.0) {
                Log.warn(where + ": " + speedKey + " = " + speed + " некорректно, заменено на 0.");
                return GrowthRule.blocked();
            }
            if (speed > PlantGrowthConfigManager.MAX_SPEED) {
                Log.warn(where + ": " + speedKey + " = " + speed + " ограничено "
                        + PlantGrowthConfigManager.MAX_SPEED + ".");
                speed = PlantGrowthConfigManager.MAX_SPEED;
            }
            return GrowthRule.ofSpeed(speed);
        }
        return null;
    }

    /**
     * Читает секцию {@code [mods.имя]} и возвращает её содержимое.
     *
     * <p>Используется для правил на целый мод.
     */
    static java.util.List<Map.Entry<String, CommentedConfig>> modSections(UnmodifiableConfig config) {
        return TomlLoader.getTables(config, "mods");
    }

    /** {@return нормализованное имя мода либо {@code null}} */
    static String normalizeNamespace(String raw, String label) {
        String value = IdUtil.normalize(raw);
        if (value == null) {
            Log.warn(label + ": некорректное имя мода \"" + raw + "\" — пропущено.");
            return null;
        }
        if (value.endsWith(":*")) {
            value = value.substring(0, value.length() - 2);
        }
        return value.isEmpty() ? null : value;
    }
}