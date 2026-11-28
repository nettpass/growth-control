package com.growthcontrol.mixin;

import com.growthcontrol.config.PlantGrowthConfigManager;
import com.growthcontrol.core.GrowthRule;
import com.growthcontrol.core.Log;
import com.growthcontrol.core.PlantClassifier;
import com.growthcontrol.core.PlantRule;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Управляет скоростью роста растений через случайный тик.
 *
 * <p>{@code BlockStateBase#randomTick} — единственная точка, через которую сервер
 * вызывает случайный тик любого блока. Перехват здесь даёт одинаковое поведение
 * для ванильных и модовых растений, включая те, что используют NeoForge-хук
 * {@code CommonHooks.canCropGrow} (пшеница, тростник, кактус и т.п.).
 *
 * <p>Поддерживаются два режима:
 * <ul>
 *   <li><b>ускорение</b> ({@code speed > 1}) — после ванильного тика выполняется
 *       дополнительное число тиков, так что скорость роста умножается. Это
 *       единственный корректный способ ускорения: повторный вызов
 *       {@code randomTick} запускает ту же ванильную логику ещё раз;</li>
 *   <li><b>замедление и запрет</b> ({@code speed < 1}) — тик отменяется
 *       с вероятностью {@code 1 - speed}, что пропорционально снижает рост.</li>
 * </ul>
 *
 * <p>Неживые блоки (почва, лёд, руда) не затрагиваются: для них
 * {@link PlantClassifier} возвращает {@code false}.
 */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockStateBaseMixin {

    /**
     * Признак того, что дополнительный тик уже выполняется в этом потоке.
     *
     * <p>Защита от рекурсии: дополнительный вызов {@code randomTick} снова проходит
     * через этот же миксин, и без флага каждый дополнительный тик порождал бы
     * новые дополнительные тики. Флаг потокобезопасен, так как тики мира
     * выполняются в одном потоке.
     */
    @Unique
    private static final ThreadLocal<Boolean> growthcontrol$inExtraTick = ThreadLocal.withInitial(() -> Boolean.FALSE);

    /**
     * Управляет случайным тиком растения.
     *
     * @param level    серверный мир
     * @param pos      позиция блока
     * @param random   генератор случайных чисел
     * @param callback информация о вызове
     */
    @Inject(method = "randomTick", at = @At("HEAD"), cancellable = true)
    private void growthcontrol$controlRandomTick(ServerLevel level, BlockPos pos,
                                                 RandomSource random, CallbackInfo callback) {
        // Вложенный вызов: это уже дополнительный тик, управлять им не нужно.
        if (growthcontrol$inExtraTick.get()) {
            return;
        }
        if (!PlantGrowthConfigManager.controlRandomTick()) {
            return;
        }

        GrowthRule growth = null;
        try {
            BlockState state = (BlockState) (Object) this;
            if (state == null || !PlantClassifier.isPlant(state)) {
                return;
            }
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
            if (id == null) {
                return;
            }
            PlantRule rule = PlantGrowthConfigManager.ruleFor(id);
            if (rule == null || rule.growth() == null) {
                return;
            }
            growth = rule.growth();
        } catch (Exception e) {
            Log.warn("Ошибка при получении правила роста растения: " + e.getMessage());
            return;
        }

        if (growth == null || !growth.enabled() || growth.isVanilla()) {
            return;
        }
        if (growth.isBlocked() || !growth.passesGate(random)) {
            callback.cancel();
            return;
        }
        // Ускорение обрабатывается ниже, после ванильного тика.
    }

    /**
     * Выполняет дополнительные тики роста при скорости выше ванильной.
     *
     * <p>Вызов происходит после того, как ванильная логика уже отработала,
     * поэтому состояние блока и его возраст соответствуют обычному росту.
     * Повторный вызов метода ограничен числом дополнительных тиков.
     */
    @Inject(method = "randomTick", at = @At("RETURN"))
    private void growthcontrol$extraRandomTicks(ServerLevel level, BlockPos pos,
                                                RandomSource random, CallbackInfo callback) {
        if (growthcontrol$inExtraTick.get()) {
            return;
        }
        if (!PlantGrowthConfigManager.controlRandomTick()) {
            return;
        }
        try {
            BlockState state = (BlockState) (Object) this;
            if (state == null || !PlantClassifier.isPlant(state)) {
                return;
            }
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
            if (id == null) {
                return;
            }
            PlantRule rule = PlantGrowthConfigManager.ruleFor(id);
            if (rule == null || rule.growth() == null) {
                return;
            }
            GrowthRule growth = rule.growth();
            if (growth == null || !growth.enabled() || growth.speed() <= GrowthRule.VANILLA_SPEED) {
                return;
            }
            // Ограничение защищает от лагов при экстремальных значениях в конфиге.
            int extra = Math.min(growth.extraTicks(random), PlantGrowthConfigManager.MAX_EXTRA_TICKS);
            if (extra <= 0) {
                return;
            }
            growthcontrol$inExtraTick.set(Boolean.TRUE);
            try {
                for (int i = 0; i < extra; i++) {
                    // Состояние могло измениться (блок вырос или сломался) — проверяем заново.
                    BlockState current = level.getBlockState(pos);
                    if (current.getBlock() != state.getBlock()) {
                        return;
                    }
                    if (!growth.passesGate(random)) {
                        return;
                    }
                    current.randomTick(level, pos, random);
                }
            } finally {
                growthcontrol$inExtraTick.set(Boolean.FALSE);
            }
        } catch (Exception e) {
            Log.warn("Ошибка при ускорении роста растения: " + e.getMessage());
        }
    }
}