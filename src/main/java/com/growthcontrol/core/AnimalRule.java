package com.growthcontrol.core;

/**
 * Правило роста животного.
 *
 * <p>Каждый компонент может быть {@code null}, что означает «унаследовать»
 * значение из правила более низкого приоритета.
 *
 * @param babyGrowth       скорость взросления детёнышей либо {@code null}
 * @param breedingCooldown скорость восстановления после размножения либо {@code null}
 * @param eggLay           частота появления яиц либо {@code null}
 */
public record AnimalRule(GrowthRule babyGrowth, GrowthRule breedingCooldown, GrowthRule eggLay) {

    /** Пустое правило: все компоненты наследуются. */
    public static AnimalRule inherit() {
        return new AnimalRule(null, null, null);
    }

    /** {@return правило, не изменяющее ванильное поведение} */
    public static AnimalRule vanilla() {
        return new AnimalRule(
                GrowthRule.passthrough(),
                GrowthRule.passthrough(),
                GrowthRule.passthrough());
    }

    /**
     * Создаёт правило с одинаковой скоростью для всех параметров.
     *
     * @param speed множитель скорости
     */
    public static AnimalRule uniform(double speed) {
        GrowthRule rule = GrowthRule.ofSpeed(speed);
        return new AnimalRule(rule, rule, rule);
    }
}