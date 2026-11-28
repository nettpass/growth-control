package com.growthcontrol.handler;

import com.growthcontrol.config.PlantGrowthConfigManager;
import com.growthcontrol.core.GrowthRule;
import com.growthcontrol.core.Log;
import com.growthcontrol.core.PlantRule;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.BonemealEvent;

/**
 * Управляет действием костной муки на растения.
 *
 * <p>Обработчик подписан на {@link BonemealEvent} — событие NeoForge, которое
 * возникает при попытке применить муку к любому блоку, включая модовые.
 *
 * <p>Скорость {@code 1.0} оставляет ванильное поведение, {@code 0} полностью
 * блокирует муку, промежуточные значения дают соответствующий шанс срабатывания.
 * При неудаче мука всё равно расходуется — так же, как в ванили при неудачной
 * попытке.
 */
public final class BonemealHandler {

    /** Единственный экземпляр обработчика. */
    public static final BonemealHandler INSTANCE = new BonemealHandler();

    private BonemealHandler() {}

    /**
     * Обрабатывает применение костной муки.
     *
     * @param event событие использования муки
     */
    @SubscribeEvent(priority = EventPriority.LOW)
    public void onBonemeal(BonemealEvent event) {
        if (event.isCanceled() || !PlantGrowthConfigManager.controlBonemeal()) {
            return;
        }
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }

        try {
            BlockState state = event.getState();
            if (state == null) {
                return;
            }
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
            if (id == null) {
                return;
            }

            PlantRule rule = PlantGrowthConfigManager.ruleFor(id);
            if (rule == null || rule.bonemeal() == null) {
                return;
            }
            GrowthRule bonemeal = rule.bonemeal();
            if (!bonemeal.enabled() || bonemeal.isVanilla()) {
                return;
            }
            if (bonemeal.isBlocked()) {
                event.setSuccessful(false);
                return;
            }
            // Вероятностный фильтр: при неудаче мука расходуется, но растение не растёт.
            if (!bonemeal.passesGate(level.getRandom())) {
                event.setSuccessful(false);
            }
        } catch (Exception e) {
            Log.warn("Ошибка при обработке костной муки: " + e.getMessage());
        }
    }
}