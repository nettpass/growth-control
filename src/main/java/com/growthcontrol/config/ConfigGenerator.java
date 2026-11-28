package com.growthcontrol.config;

import com.growthcontrol.core.Log;
import com.growthcontrol.core.PlantClassifier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Создаёт файлы конфигурации и обновляет справочные списки растений и животных.
 *
 * <p>Файлы делятся на две категории:
 * <ul>
 *   <li><b>Пользовательские</b> — {@code settings.toml} и {@code README.txt}.
 *       Создаются один раз и никогда не изменяются модом, поэтому правки
 *       пользователя сохраняются всегда;</li>
 *   <li><b>Справочные</b> — {@code available_plants.toml} и
 *       {@code available_animals.toml}. Это <b>закомментированные</b> списки
 *       доступных идентификаторов: они ничего не настраивают и перегенерируются
 *       при запуске, чтобы отражать установленные моды.</li>
 * </ul>
 *
 * <p>Именно поэтому справочные списки больше не могут переопределить настройки:
 * в них нет активных строк, только комментарии-примеры.
 */
public final class ConfigGenerator {

    /** Имя справочного файла со списком растений. */
    public static final String AVAILABLE_PLANTS = "available_plants.toml";
    /** Имя справочного файла со списком животных. */
    public static final String AVAILABLE_ANIMALS = "available_animals.toml";
    /** Имя основного файла настроек. */
    public static final String SETTINGS = "settings.toml";
    /** Имя файла с краткой справкой. */
    public static final String README = "README.txt";

    private ConfigGenerator() {}

    /** Создаёт отсутствующие файлы конфигурации и обновляет справочные списки. */
    public static void ensureFiles(Path configDir) {
        Path dir = configDir.resolve(PlantGrowthConfigManager.DIRECTORY);
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            Log.error("Не удалось создать каталог конфигурации " + dir, e);
            return;
        }

        TomlLoader.createIfMissing(dir.resolve(SETTINGS), SettingsTemplate.render());
        TomlLoader.createIfMissing(dir.resolve(README), settingsReadme());

        // Справочные списки всегда перегенерируются: они состоят из комментариев.
        writeFile(dir.resolve(AVAILABLE_PLANTS), availablePlants());
        writeFile(dir.resolve(AVAILABLE_ANIMALS), availableAnimals());

        cleanLegacyFiles(dir);
    }

    /**
     * Удаляет файлы старого формата, которые могли сбрасывать настройки.
     *
     * <p>Раньше существовали {@code plants_vanilla.toml} и {@code animals_vanilla.toml}
     * с активными правилами {@code speed = 1.0} для всех объектов. Такие правила
     * перекрывали любые настройки по умолчанию, поэтому файлы удаляются,
     * а пользователю выдаётся предупреждение.
     */
    private static void cleanLegacyFiles(Path dir) {
        String[] legacy = {
                "plants.toml", "animals.toml",
                "plants_vanilla.toml", "animals_vanilla.toml",
                "plants_modded.toml", "animals_modded.toml"
        };
        List<String> removed = new ArrayList<>();
        for (String name : legacy) {
            Path path = dir.resolve(name);
            try {
                if (Files.deleteIfExists(path)) {
                    removed.add(name);
                }
            } catch (IOException e) {
                Log.warn("Не удалось удалить устаревший файл " + name + ": " + e.getMessage());
            }
        }
        if (!removed.isEmpty()) {
            Log.info("Удалены файлы старого формата: " + String.join(", ", removed)
                    + ". Все настройки теперь хранятся в " + SETTINGS + ".");
        }
    }

    private static void writeFile(Path path, String content) {
        try {
            Files.writeString(path, content, StandardCharsets.UTF_8);
        } catch (IOException e) {
            Log.warn("Не удалось записать " + path.getFileName() + ": " + e.getMessage());
        }
    }

    // -----------------------------------------------------------------
    // Справочные списки (только комментарии)
    // -----------------------------------------------------------------

    /**
     * Формирует справочный список растений.
     *
     * <p>Все строки закомментированы: файл служит подсказкой при заполнении
     * {@code settings.toml} и не влияет на работу мода.
     */
    private static String availablePlants() {
        // Группируем по смыслу, чтобы список было удобно читать.
        TreeMap<String, TreeSet<String>> groups = new TreeMap<>();
        groups.put("Злаки и овощи", new TreeSet<>());
        groups.put("Деревья и саженцы", new TreeSet<>());
        groups.put("Цветы и декоративные", new TreeSet<>());
        groups.put("Ягоды и прочее", new TreeSet<>());
        groups.put("Модовые растения", new TreeSet<>());

        for (Block block : BuiltInRegistries.BLOCK) {
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
            if (id == null) {
                continue;
            }
            BlockState state = block.defaultBlockState();
            if (!PlantClassifier.isPlant(state)) {
                continue;
            }
            String path = id.getPath();
            if (path.endsWith("_air") || path.contains("potted_")) {
                continue;
            }
            String full = id.getNamespace() + ":" + path;

            if (!"minecraft".equals(id.getNamespace())) {
                groups.get("Модовые растения").add(full);
            } else if (state.is(net.minecraft.tags.BlockTags.CROPS)
                    || path.contains("wheat") || path.contains("carrot") || path.contains("potato")
                    || path.contains("beetroot") || path.contains("nether_wart")
                    || path.contains("sugar_cane") || path.contains("cactus")
                    || path.contains("bamboo") || path.contains("kelp") || path.contains("seagrass")) {
                groups.get("Злаки и овощи").add(full);
            } else if (state.is(net.minecraft.tags.BlockTags.SAPLINGS)
                    || path.contains("sapling") || path.contains("propagule")
                    || path.contains("mangrove")) {
                groups.get("Деревья и саженцы").add(full);
            } else if (state.is(net.minecraft.tags.BlockTags.FLOWERS)
                    || path.contains("flower") || path.contains("tulip")
                    || path.contains("lily") || path.contains("dripleaf")) {
                groups.get("Цветы и декоративные").add(full);
            } else {
                groups.get("Ягоды и прочее").add(full);
            }
        }

        StringBuilder out = new StringBuilder();
        out.append("# ============================================================\n");
        out.append("#  Growth Control — СПРАВОЧНИК доступных растений\n");
        out.append("# ============================================================\n");
        out.append("#\n");
        out.append("# Этот файл ничего не настраивает. Здесь просто перечислены\n");
        out.append("# идентификаторы всех растений, которые видит мод, — чтобы вам\n");
        out.append("# было что скопировать в settings.toml.\n");
        out.append("#\n");
        out.append("# Файл перегенерируется при каждом запуске игры.\n");
        out.append("#\n");
        out.append("# Как задать своё правило — скопируйте нужный кусок в settings.toml\n");
        out.append("# и уберите знаки # в начале строк:\n");
        out.append("#\n");
        out.append("#   [plants.\"minecraft:wheat\"]\n");
        out.append("#   speed = 2.0\n");
        out.append("#\n");
        out.append("# ============================================================\n");

        for (var entry : groups.entrySet()) {
            if (entry.getValue().isEmpty()) {
                continue;
            }
            out.append('\n');
            out.append("# --- ").append(entry.getKey())
                    .append(" (").append(entry.getValue().size()).append(") ---\n");
            for (String id : entry.getValue()) {
                out.append("#   ").append(id).append('\n');
            }
        }
        return out.toString();
    }

    /** Формирует справочный список животных (только комментарии). */
    private static String availableAnimals() {
        TreeMap<String, TreeSet<String>> groups = new TreeMap<>();
        groups.put("Домашние животные", new TreeSet<>());
        groups.put("Дикие животные", new TreeSet<>());
        groups.put("Водные и прочие", new TreeSet<>());
        groups.put("Модовые животные", new TreeSet<>());

        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
            if (id == null || !isAgeable(type)) {
                continue;
            }
            String path = id.getPath();
            String full = id.getNamespace() + ":" + path;

            if (!"minecraft".equals(id.getNamespace())) {
                groups.get("Модовые животные").add(full);
            } else if (path.equals("cow") || path.equals("pig") || path.equals("sheep")
                    || path.equals("chicken") || path.equals("rabbit") || path.equals("horse")
                    || path.equals("donkey") || path.equals("mule") || path.equals("llama")
                    || path.equals("goat") || path.equals("camel") || path.equals("cat")
                    || path.equals("wolf") || path.equals("ocelot") || path.equals("fox")) {
                groups.get("Домашние животные").add(full);
            } else if (path.contains("axolotl") || path.contains("turtle")
                    || path.contains("dolphin") || path.contains("squid")
                    || path.contains("frog") || path.contains("fish")
                    || path.equals("bat") || path.equals("bee") || path.equals("allay")
                    || path.equals("sniffer") || path.equals("armadillo")) {
                groups.get("Водные и прочие").add(full);
            } else {
                groups.get("Дикие животные").add(full);
            }
        }

        StringBuilder out = new StringBuilder();
        out.append("# ============================================================\n");
        out.append("#  Growth Control — СПРАВОЧНИК доступных животных\n");
        out.append("# ============================================================\n");
        out.append("#\n");
        out.append("# Этот файл ничего не настраивает. Здесь перечислены\n");
        out.append("# идентификаторы всех животных с механикой взросления.\n");
        out.append("#\n");
        out.append("# Файл перегенерируется при каждом запуске игры.\n");
        out.append("#\n");
        out.append("# Пример правила для settings.toml:\n");
        out.append("#\n");
        out.append("#   [animals.\"minecraft:cow\"]\n");
        out.append("#   baby_speed = 3.0\n");
        out.append("#   breeding_speed = 0.5\n");
        out.append("#\n");
        out.append("# ============================================================\n");

        for (var entry : groups.entrySet()) {
            if (entry.getValue().isEmpty()) {
                continue;
            }
            out.append('\n');
            out.append("# --- ").append(entry.getKey())
                    .append(" (").append(entry.getValue().size()).append(") ---\n");
            for (String id : entry.getValue()) {
                out.append("#   ").append(id).append('\n');
            }
        }
        return out.toString();
    }

    /**
     * Проверяет, есть ли у существа механика взросления.
     *
     * <p>Признак — мирная категория моба; жители исключены, так как растут
     * по отдельным правилам и не имеют детёнышей в обычном смысле.
     */
    public static boolean isAgeable(EntityType<?> type) {
        if (type == null) {
            return false;
        }
        MobCategory category = type.getCategory();
        boolean peaceful = category == MobCategory.CREATURE
                || category == MobCategory.AMBIENT
                || category == MobCategory.AXOLOTLS
                || category == MobCategory.WATER_CREATURE
                || category == MobCategory.WATER_AMBIENT;
        if (!peaceful) {
            return false;
        }
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
        if (id == null) {
            return false;
        }
        String path = id.getPath();
        return !path.contains("villager") && !path.contains("wandering_trader");
    }

    // -----------------------------------------------------------------
    // Списки для команды /growthcontrol list
    // -----------------------------------------------------------------

    /** {@return список растений в формате {@code namespace:path}} */
    public static List<String> listPlants(boolean onlyModded) {
        List<String> result = new ArrayList<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
            if (id == null || (onlyModded && "minecraft".equals(id.getNamespace()))) {
                continue;
            }
            if (!PlantClassifier.isPlant(block.defaultBlockState())) {
                continue;
            }
            result.add(id.getNamespace() + ":" + id.getPath());
        }
        result.sort(String::compareTo);
        return result;
    }

    /** {@return список животных в формате {@code namespace:path}} */
    public static List<String> listAnimals(boolean onlyModded) {
        List<String> result = new ArrayList<>();
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
            if (id == null || (onlyModded && "minecraft".equals(id.getNamespace()))) {
                continue;
            }
            if (!isAgeable(type)) {
                continue;
            }
            result.add(id.getNamespace() + ":" + id.getPath());
        }
        result.sort(Comparator.naturalOrder());
        return result;
    }

    /** Текст краткой справки рядом с конфигом. */
    private static String settingsReadme() {
        return """
                Growth Control — краткая справка
                ================================

                Все настройки находятся в файле settings.toml.
                Он создаётся один раз и никогда не перезаписывается модом,
                поэтому ваши изменения сохраняются навсегда.

                Файлы available_plants.toml и available_animals.toml —
                это справочники. В них только комментарии, они ничего
                не настраивают и обновляются автоматически.

                Изменения применяются сами, без перезапуска игры:
                достаточно сохранить settings.toml, и через пару секунд
                мод перечитает его. В логе появится строка
                "Настройки перезагружены".

                Принудительно перечитать настройки можно командой:
                    /growthcontrol reload

                Проверить, что получилось для конкретного растения:
                    /growthcontrol rule minecraft:wheat

                Посмотреть текущее состояние:
                    /growthcontrol info

                Справка по всем командам: /growthcontrol help
                """;
    }
}