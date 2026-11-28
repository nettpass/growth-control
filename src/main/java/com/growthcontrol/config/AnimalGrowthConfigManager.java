package com.growthcontrol.config;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.growthcontrol.core.AnimalRule;
import com.growthcontrol.core.GrowthRule;
import com.growthcontrol.core.IdUtil;
import com.growthcontrol.core.Log;
import com.growthcontrol.core.RuleSet;
import net.minecraft.resources.ResourceLocation;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * Загружает правила роста животных из единого файла {@code settings.toml}.
 *
 * <p>Читаются разделы:
 * <ul>
 *   <li>{@code [animals]} — общие переключатели и правило по умолчанию;</li>
 *   <li>{@code [animals."мод:животное"]} — правила для конкретных животных;</li>
 *   <li>{@code [mods.имя]} — правила для целых модов.</li>
 * </ul>
 */
public final class AnimalGrowthConfigManager {

    private static volatile RuleSet<AnimalRule> rules = emptyRuleSet();
    private static volatile boolean enabled = true;
    private static volatile boolean controlBabyGrowth = true;
    private static volatile boolean controlBreedingCooldown = true;
    private static volatile boolean controlEggLay = true;
    private static volatile double defaultSpeed = 1.0;

    private AnimalGrowthConfigManager() {}

    private static RuleSet<AnimalRule> emptyRuleSet() {
        return RuleSet.<AnimalRule>builder(AnimalGrowthConfigManager::merge)
                .fallback(AnimalRule.vanilla())
                .build();
    }

    /** Объединяет правила: заданные поля {@code override} побеждают. */
    private static AnimalRule merge(AnimalRule base, AnimalRule override) {
        if (override == null) {
            return base;
        }
        if (base == null) {
            return override;
        }
        return new AnimalRule(
                override.babyGrowth() != null ? override.babyGrowth() : base.babyGrowth(),
                override.breedingCooldown() != null ? override.breedingCooldown() : base.breedingCooldown(),
                override.eggLay() != null ? override.eggLay() : base.eggLay());
    }

    /** {@return true, если управление ростом животных включено} */
    public static boolean enabled() {
        return enabled;
    }

    /** {@return true, если включено управление взрослением детёнышей} */
    public static boolean controlBabyGrowth() {
        return enabled && controlBabyGrowth;
    }

    /** {@return true, если включён контроль паузы после размножения} */
    public static boolean controlBreedingCooldown() {
        return enabled && controlBreedingCooldown;
    }

    /** {@return true, если включён контроль появления яиц} */
    public static boolean controlEggLay() {
        return enabled && controlEggLay;
    }

    /** {@return множитель скорости по умолчанию} */
    public static double defaultSpeed() {
        return defaultSpeed;
    }

    /** {@return правило для сущности; никогда не {@code null}} */
    public static AnimalRule ruleFor(ResourceLocation id) {
        return rules.resolve(id);
    }

    /** {@return текущий набор правил} */
    public static RuleSet<AnimalRule> currentRules() {
        return rules;
    }

    /**
     * Загружает (или перезагружает) настройки животных.
     *
     * @param settings путь к {@code settings.toml}
     */
    public static synchronized void load(Path settings) {
        RuleSet.Builder<AnimalRule> builder =
                RuleSet.<AnimalRule>builder(AnimalGrowthConfigManager::merge).fallback(AnimalRule.vanilla());

        TomlLoader.Parsed parsed = TomlLoader.load(settings);
        if (!parsed.ok()) {
            Log.warn("Не удалось прочитать настройки животных: " + parsed.error()
                    + " — используются ванильные значения.");
            resetGlobals();
            rules = emptyRuleSet();
            return;
        }

        UnmodifiableConfig config = parsed.config();
        readGlobals(config);
        readDefaults(config, builder);
        readModSections(config, builder);
        readAnimalSections(config, builder);

        rules = builder.build();
        Log.info("Животные: правил " + rules.exactCount()
                + ", по модам " + rules.namespaceCount()
                + "; скорость по умолчанию " + defaultSpeed + ".");
    }

    private static void readGlobals(UnmodifiableConfig config) {
        enabled = TomlLoader.getBoolean(config, "animals.enabled",
                TomlLoader.getBoolean(config, "general.enabled", true));
        controlBabyGrowth = TomlLoader.getBoolean(config, "animals.control_baby_growth", true);
        controlBreedingCooldown = TomlLoader.getBoolean(config, "animals.control_breeding_cooldown", true);
        controlEggLay = TomlLoader.getBoolean(config, "animals.control_egg_lay", true);
        defaultSpeed = TomlLoader.getDouble(config, "animals.default_speed", 1.0);
    }

    private static void resetGlobals() {
        enabled = true;
        controlBabyGrowth = true;
        controlBreedingCooldown = true;
        controlEggLay = true;
        defaultSpeed = 1.0;
    }

    private static void readDefaults(UnmodifiableConfig config, RuleSet.Builder<AnimalRule> builder) {
        double animalDefault = TomlLoader.getDouble(config, "defaults.animals_speed", Double.NaN);
        double speed = Double.isNaN(animalDefault) ? defaultSpeed : animalDefault;
        builder.fallback(AnimalRule.uniform(speed));
    }

    private static void readModSections(UnmodifiableConfig config, RuleSet.Builder<AnimalRule> builder) {
        for (Map.Entry<String, CommentedConfig> entry : SettingsSupport.modSections(config)) {
            String namespace = SettingsSupport.normalizeNamespace(entry.getKey(), "mods");
            if (namespace == null) {
                continue;
            }
            AnimalRule rule = parseRule(entry.getValue(), "mods." + entry.getKey());
            if (rule.babyGrowth() != null || rule.breedingCooldown() != null || rule.eggLay() != null) {
                builder.namespace(namespace, rule);
            }
        }
    }

    private static void readAnimalSections(UnmodifiableConfig config, RuleSet.Builder<AnimalRule> builder) {
        List<Map.Entry<String, CommentedConfig>> sections = TomlLoader.getTables(config, "animals");
        for (Map.Entry<String, CommentedConfig> entry : sections) {
            String raw = entry.getKey();
            if (raw.equals("enabled") || raw.startsWith("control_") || raw.startsWith("default_")) {
                continue;
            }
            String key = IdUtil.normalize(raw);
            if (key == null) {
                Log.warn("settings.toml: некорректный идентификатор животного \"" + raw + "\" — пропущено.");
                continue;
            }
            AnimalRule rule = parseRule(entry.getValue(), "animals." + raw);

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
     * Разбирает секцию животного.
     *
     * <p>Ключ {@code speed} задаёт все три параметра сразу; уточняющие ключи
     * {@code baby_speed}, {@code breeding_speed}, {@code egg_speed} переопределяют
     * отдельные значения.
     */
    private static AnimalRule parseRule(UnmodifiableConfig section, String where) {
        GrowthRule shared = SettingsSupport.parseGrowth(section, "speed", "chance", where);
        GrowthRule baby = SettingsSupport.parseGrowth(section, "baby_speed", "baby_chance", where);
        GrowthRule breeding = SettingsSupport.parseGrowth(section, "breeding_speed", "breeding_chance", where);
        GrowthRule egg = SettingsSupport.parseGrowth(section, "egg_speed", "egg_chance", where);

        if (shared != null) {
            if (baby == null) {
                baby = shared;
            }
            if (breeding == null) {
                breeding = shared;
            }
            if (egg == null) {
                egg = shared;
            }
        }
        return new AnimalRule(baby, breeding, egg);
    }

    /** Сбрасывает состояние к ванильному при выгрузке мира. */
    public static synchronized void reset() {
        rules = emptyRuleSet();
        resetGlobals();
    }
}