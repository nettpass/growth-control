package com.growthcontrol.command;

import com.growthcontrol.GrowthControl;
import com.growthcontrol.config.AnimalGrowthConfigManager;
import com.growthcontrol.config.ConfigGenerator;
import com.growthcontrol.config.PlantGrowthConfigManager;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import com.growthcontrol.core.PlantClassifier;
import com.growthcontrol.core.PlantRule;

import java.util.List;

/**
 * Команда {@code /growthcontrol} для диагностики и перезагрузки настроек.
 *
 * <p>Доступна операторам. Подкоманды:
 * <ul>
 *   <li>{@code reload} — перечитать файлы конфигурации без перезапуска;</li>
 *   <li>{@code info} — показать текущее состояние правил;</li>
 *   <li>{@code list plants|animals [modded]} — вывести доступные идентификаторы;</li>
 *   <li>{@code rule <id>} — показать действующее правило для блока или сущности.</li>
 * </ul>
 */
public final class GrowthCommand {

    /** Максимум строк, выводимых в чат за один вызов. */
    private static final int CHAT_LIMIT = 60;

    /** Верхняя граница для команды симуляции тиков. */
    private static final int MAX_SIMULATED_TICKS = 100000;

    private GrowthCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("growthcontrol")
                .requires(source -> source.hasPermission(2))
                .executes(GrowthCommand::help)
                .then(Commands.literal("help")
                        .executes(GrowthCommand::help))
                .then(Commands.literal("reload")
                        .executes(GrowthCommand::reload))
                .then(Commands.literal("info")
                        .executes(GrowthCommand::info))
                .then(Commands.literal("list")
                        .then(Commands.literal("plants")
                                .executes(ctx -> list(ctx, true, false))
                                .then(Commands.literal("modded")
                                        .executes(ctx -> list(ctx, true, true))))
                        .then(Commands.literal("animals")
                                .executes(ctx -> list(ctx, false, false))
                                .then(Commands.literal("modded")
                                        .executes(ctx -> list(ctx, false, true)))))
                .then(Commands.literal("rule")
                        .then(Commands.argument("id", StringArgumentType.greedyString())
                                .executes(GrowthCommand::rule)))
                .then(Commands.literal("simulate")
                        .then(Commands.argument("pos",
                                        net.minecraft.commands.arguments.coordinates.BlockPosArgument.blockPos())
                                .then(Commands.argument("ticks",
                                                IntegerArgumentType.integer(1, MAX_SIMULATED_TICKS))
                                        .executes(GrowthCommand::simulate)))));
    }

    private static int help(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        source.sendSuccess(() -> Component.literal("§6=== Growth Control ==="), false);
        source.sendSuccess(() -> Component.literal(
                "§7Настройки: §fconfig/growthcontrol/settings.toml"), false);
        source.sendSuccess(() -> Component.literal(
                "§7Файл перечитывается сам при сохранении."), false);
        source.sendSuccess(() -> Component.literal("§7"), false);
        source.sendSuccess(() -> Component.literal(
                "§6/growthcontrol reload §7— перечитать настройки вручную"), false);
        source.sendSuccess(() -> Component.literal(
                "§6/growthcontrol info §7— текущее состояние"), false);
        source.sendSuccess(() -> Component.literal(
                "§6/growthcontrol rule <id> §7— правило для растения или животного"), false);
        source.sendSuccess(() -> Component.literal(
                "§6/growthcontrol list plants|animals [modded] §7— доступные идентификаторы"), false);
        source.sendSuccess(() -> Component.literal(
                "§6/growthcontrol simulate <x> <y> <z> <тиков> §7— проверить рост блока"), false);
        return 1;
    }

    private static int reload(CommandContext<CommandSourceStack> ctx) {
        GrowthControl.reload();
        ctx.getSource().sendSuccess(() -> Component.literal(
                "[Growth Control] Настройки перечитаны из settings.toml."), true);
        return 1;
    }

    private static int info(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        var plantRules = PlantGrowthConfigManager.currentRules();
        var animalRules = AnimalGrowthConfigManager.currentRules();

        source.sendSuccess(() -> Component.literal("§6=== Growth Control ==="), false);
        source.sendSuccess(() -> Component.literal(
                "§7Растения: " + state(PlantGrowthConfigManager.enabled())
                        + "§7, точных правил: §f" + plantRules.exactCount()
                        + "§7, по модам: §f" + plantRules.namespaceCount()
                        + "§7, скорость: §f" + PlantGrowthConfigManager.defaultSpeed()), false);
        source.sendSuccess(() -> Component.literal(
                "§7  случайный тик: " + flag(PlantGrowthConfigManager.controlRandomTick())
                        + "§7, костная мука: " + flag(PlantGrowthConfigManager.controlBonemeal())), false);
        source.sendSuccess(() -> Component.literal(
                "§7Животные: " + state(AnimalGrowthConfigManager.enabled())
                        + "§7, точных правил: §f" + animalRules.exactCount()
                        + "§7, по модам: §f" + animalRules.namespaceCount()
                        + "§7, скорость: §f" + AnimalGrowthConfigManager.defaultSpeed()), false);
        source.sendSuccess(() -> Component.literal(
                "§7  взросление: " + flag(AnimalGrowthConfigManager.controlBabyGrowth())
                        + "§7, размножение: " + flag(AnimalGrowthConfigManager.controlBreedingCooldown())
                        + "§7, яйца: " + flag(AnimalGrowthConfigManager.controlEggLay())), false);
        return 1;
    }

    private static String state(boolean value) {
        return value ? "§aвкл" : "§cвыкл";
    }

    private static String flag(boolean value) {
        return value ? "§aда" : "§cнет";
    }

    private static int list(CommandContext<CommandSourceStack> ctx, boolean plants, boolean modded) {
        List<String> ids = plants
                ? ConfigGenerator.listPlants(modded)
                : ConfigGenerator.listAnimals(modded);
        String what = plants ? "растений" : "животных";
        String suffix = modded ? " (только моды)" : "";

        ctx.getSource().sendSuccess(() -> Component.literal(
                "§6=== " + what + suffix + ": §f" + ids.size() + " §6==="), false);

        int limit = Math.min(ids.size(), CHAT_LIMIT);
        for (int i = 0; i < limit; i++) {
            String id = ids.get(i);
            ctx.getSource().sendSuccess(() -> Component.literal("  §7" + id), false);
        }
        if (ids.size() > limit) {
            ctx.getSource().sendSuccess(() -> Component.literal(
                    "§7... и ещё " + (ids.size() - limit) + ". Уточните список через modded."), false);
        }
        return ids.size();
    }

    private static int rule(CommandContext<CommandSourceStack> ctx) {
        String raw = StringArgumentType.getString(ctx, "id").trim();
        if (!raw.contains(":")) {
            raw = "minecraft:" + raw;
        }
        ResourceLocation id = ResourceLocation.tryParse(raw);
        if (id == null) {
            ctx.getSource().sendFailure(Component.literal("Некорректный идентификатор: " + raw));
            return 0;
        }

        if (BuiltInRegistries.BLOCK.containsKey(id)) {
            var rule = PlantGrowthConfigManager.ruleFor(id);
            ctx.getSource().sendSuccess(() -> Component.literal(
                    "§6Растение §f" + id + "§6: рост §f" + rule.growth()
                            + "§6, мука §f" + rule.bonemeal()), false);
            return 1;
        }
        if (BuiltInRegistries.ENTITY_TYPE.containsKey(id)) {
            var rule = AnimalGrowthConfigManager.ruleFor(id);
            ctx.getSource().sendSuccess(() -> Component.literal(
                    "§6Животное §f" + id + "§6: взросление §f" + rule.babyGrowth()
                            + "§6, размножение §f" + rule.breedingCooldown()
                            + "§6, яйца §f" + rule.eggLay()), false);
            return 1;
        }
        ctx.getSource().sendFailure(Component.literal(
                "Объект не найден: " + id + " (нет ни среди блоков, ни среди сущностей)"));
        return 0;
    }

    /**
     * Прогоняет указанное число случайных тиков для блока под источником команды.
     *
     * <p>Команда вызывает тот же {@code randomTick}, что и сервер, поэтому
     * поведение полностью совпадает с реальным ростом. Полезна для проверки
     * настроек, когда нет времени ждать естественного роста.
     */
    private static int simulate(CommandContext<CommandSourceStack> ctx) {
        int ticks = IntegerArgumentType.getInteger(ctx, "ticks");
        CommandSourceStack source = ctx.getSource();

        if (!(source.getLevel() instanceof net.minecraft.server.level.ServerLevel level)) {
            source.sendFailure(Component.literal("Команда доступна только на сервере."));
            return 0;
        }

        BlockPos pos = net.minecraft.commands.arguments.coordinates.BlockPosArgument.getBlockPos(ctx, "pos");
        BlockState state = level.getBlockState(pos);
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());

        if (id == null || !PlantClassifier.isPlant(state)) {
            source.sendFailure(Component.literal(
                    "Блок " + (id == null ? "неизвестен" : id.toString())
                            + " не является растением — симуляция не имеет смысла."));
            return 0;
        }

        PlantRule rule = PlantGrowthConfigManager.ruleFor(id);
        source.sendSuccess(() -> Component.literal(
                "§6Симуляция §f" + ticks + " §6тиков, правило роста: §f" + rule.growth()), false);

        RandomSource random = level.getRandom();
        int changed = 0;
        for (int i = 0; i < ticks; i++) {
            BlockState before = level.getBlockState(pos);
            if (before.getBlock() != state.getBlock()) {
                break;
            }
            before.randomTick(level, pos, random);
            if (!level.getBlockState(pos).equals(before)) {
                changed++;
            }
        }

        int changes = changed;
        source.sendSuccess(() -> Component.literal(
                "§6Готово: изменений состояния §f" + changes + " §6за §f" + ticks + " §6тиков."), false);
        return changed;
    }
}