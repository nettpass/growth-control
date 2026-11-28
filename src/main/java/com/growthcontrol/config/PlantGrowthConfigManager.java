package com.growthcontrol.config;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.growthcontrol.core.GrowthRule;
import com.growthcontrol.core.IdUtil;
import com.growthcontrol.core.Log;
import com.growthcontrol.core.PlantClassifier;
import com.growthcontrol.core.PlantRule;
import com.growthcontrol.core.RuleSet;
import net.minecraft.resources.ResourceLocation;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * Загружает правила роста растений из единого файла {@code settings.toml}.
 *
 * <p>Читаются разделы:
 * <ul>
 *   <li>{@code [plants]} — общие переключатели и правило по умолчанию;</li>
 *   <li>{@code [plants."мод:растение"]} — правила для конкретных растений;</li>
 *   <li>{@code [mods.имя]} — правила для целых модов.</li>
 * </ul>
 *
 * <p>Правила объединяются каскадом: конкретное растение важнее мода,
 * мод важнее значения по умолчанию. Незаданные параметры наследуются.
 */
public final class PlantGrowthConfigManager {

    /** Имя каталога конфигурации мода внутри {@code config}. */
    public static final String DIRECTORY = "growthcontrol";

    /** Максимальный множитель скорости, принимаемый из конфига. */
    public static final double MAX_SPEED = 50.0;

    /** Максимальное число дополнительных тиков роста за один случайный тик. */
    public static final int MAX_EXTRA_TICKS = 16;

    private static volatile RuleSet<PlantRule> rules = emptyRuleSet();
    private static volatile boolean enabled = true;
    private static volatile boolean controlGrowth = true;
    private static volatile boolean controlBonemeal = true;
    private static volatile double defaultSpeed = 1.0;
    private static volatile double defaultBonemealSpeed = 1.0;

    private PlantGrowthConfigManager() {}

    private static RuleSet<PlantRule> emptyRuleSet() {
        return RuleSet.<PlantRule>builder(PlantGrowthConfigManager::merge)
                .fallback(PlantRule.vanilla())
                .build();
    }

    /** Объединяет правила: заданные поля {@code override} побеждают. */
    private static PlantRule merge(PlantRule base, PlantRule override) {
        if (override == null) {
            return base;
        }
        if (base == null) {
            return override;
        }
        return new PlantRule(
                override.growth() != null ? override.growth() : base.growth(),
                override.bonemeal() != null ? override.bonemeal() : base.bonemeal());
    }

    /** {@return true, если управление ростом растений включено} */
    public static boolean enabled() {
        return enabled;
    }

    /** {@return true, если нужно управлять ростом при случайном тике} */
    public static boolean controlRandomTick() {
        return enabled && controlGrowth;
    }

    /** {@return true, если нужно управлять действием костной муки} */
    public static boolean controlBonemeal() {
        return enabled && controlBonemeal;
    }

    /** {@return множитель скорости роста по умолчанию} */
    public static double defaultSpeed() {
        return defaultSpeed;
    }

    /** {@return множитель скорости костной муки по умолчанию} */
    public static double defaultBonemealSpeed() {
        return defaultBonemealSpeed;
    }

    /** {@return правило для блока; никогда не {@code null}} */
    public static PlantRule ruleFor(ResourceLocation id) {
        return rules.resolve(id);
    }

    /** {@return текущий набор правил} */
    public static RuleSet<PlantRule> currentRules() {
        return rules;
    }

    /**
     * Загружает (или перезагружает) настройки растений.
     *
     * @param settings путь к {@code settings.toml}
     */
    public static synchronized void load(Path settings) {
        RuleSet.Builder<PlantRule> builder =
                RuleSet.<PlantRule>builder(PlantGrowthConfigManager::merge).fallback(PlantRule.vanilla());

        TomlLoader.Parsed parsed = TomlLoader.load(settings);
        if (!parsed.ok()) {
            Log.warn("Не удалось прочитать настройки растений: " + parsed.error()
                    + " — используются ванильные значения.");
            resetGlobals();
            rules = emptyRuleSet();
            PlantClassifier.invalidateCache();
            return;
        }

        UnmodifiableConfig config = parsed.config();
        readGlobals(config);
        readDefaults(config, builder);
        readModSections(config, builder);
        readPlantSections(config, builder);

        rules = builder.build();
        PlantClassifier.invalidateCache();
        Log.info("Растения: правил " + rules.exactCount()
                + ", по модам " + rules.namespaceCount()
                + "; скорость по умолчанию " + defaultSpeed + ".");
    }

    private static void readGlobals(UnmodifiableConfig config) {
        enabled = TomlLoader.getBoolean(config, "plants.enabled",
                TomlLoader.getBoolean(config, "general.enabled", true));
        controlGrowth = TomlLoader.getBoolean(config, "plants.control_growth", true);
        controlBonemeal = TomlLoader.getBoolean(config, "plants.control_bonemeal", true);
        defaultSpeed = TomlLoader.getDouble(config, "plants.default_speed", 1.0);
        defaultBonemealSpeed = TomlLoader.getDouble(config, "plants.default_bonemeal_speed", defaultSpeed);
    }

    private static void resetGlobals() {
        enabled = true;
        controlGrowth = true;
        controlBonemeal = true;
        defaultSpeed = 1.0;
        defaultBonemealSpeed = 1.0;
    }

    private static void readDefaults(UnmodifiableConfig config, RuleSet.Builder<PlantRule> builder) {
        double plantDefault = TomlLoader.getDouble(config, "defaults.plants_speed", Double.NaN);
        double speed = Double.isNaN(plantDefault) ? defaultSpeed : plantDefault;
        GrowthRule growth = GrowthRule.ofSpeed(speed);
        GrowthRule bonemeal = GrowthRule.ofSpeed(
                Double.isNaN(plantDefault) ? defaultBonemealSpeed : speed);
        builder.fallback(new PlantRule(growth, bonemeal));
    }

    private static void readModSections(UnmodifiableConfig config, RuleSet.Builder<PlantRule> builder) {
        for (Map.Entry<String, CommentedConfig> entry : SettingsSupport.modSections(config)) {
            String namespace = SettingsSupport.normalizeNamespace(entry.getKey(), "mods");
            if (namespace == null) {
                continue;
            }
            PlantRule rule = parseRule(entry.getValue(), "mods." + entry.getKey());
            if (rule.growth() != null || rule.bonemeal() != null) {
                builder.namespace(namespace, rule);
            }
        }
    }

    private static void readPlantSections(UnmodifiableConfig config, RuleSet.Builder<PlantRule> builder) {
        List<Map.Entry<String, CommentedConfig>> sections = TomlLoader.getTables(config, "plants");
        for (Map.Entry<String, CommentedConfig> entry : sections) {
            String raw = entry.getKey();
            // Служебные ключи раздела plants не являются правилами растений.
            if (raw.equals("enabled") || raw.startsWith("control_") || raw.startsWith("default_")) {
                continue;
            }
            String key = IdUtil.normalize(raw);
            if (key == null) {
                Log.warn("settings.toml: некорректный идентификатор растения \"" + raw + "\" — пропущено.");
                continue;
            }
            PlantRule rule = parseRule(entry.getValue(), "plants." + raw);

            String wildcard = IdUtil.namespaceOfWildcard(key);
            if (wildcard != null) {
                builder.namespace(wildcard, rule);
                continue;
            }
            ResourceLocation id = IdUtil.parse(key);
            if (id != null) {
                builder.exact(id, rule);
            }
        }
    }

    /**
     * Разбирает секцию растения.
     *
     * <p>Ключи: {@code speed}, {@code chance}, {@code bonemeal_speed}, {@code bonemeal_chance}.
     */
    private static PlantRule parseRule(UnmodifiableConfig section, String where) {
        GrowthRule growth = SettingsSupport.parseGrowth(section, "speed", "chance", where);
        GrowthRule bonemeal = SettingsSupport.parseGrowth(section, "bonemeal_speed", "bonemeal_chance", where);
        return new PlantRule(growth, bonemeal);
    }

    /** Сбрасывает состояние к ванильному при выгрузке мира. */
    public static synchronized void reset() {
        rules = emptyRuleSet();
        resetGlobals();
        PlantClassifier.invalidateCache();
    }
}