package com.growthcontrol.core;

/**
 * Правило роста растения.
 *
 * <p>Каждый компонент может быть {@code null}, что означает «унаследовать»
 * значение из правила более низкого приоритета (сначала правило мода,
 * затем правило по умолчанию). Это позволяет задавать в конфиге только
 * нужные параметры, не дублируя остальные.
 *
 * @param growth   правило случайных тиков либо {@code null} для наследования
 * @param bonemeal правило костной муки либо {@code null} для наследования
 */
public record PlantRule(GrowthRule growth, GrowthRule bonemeal) {

    /** Пустое правило: все компоненты наследуются. */
    public static PlantRule inherit() {
        return new PlantRule(null, null);
    }

    /** {@return правило, не изменяющее ванильное поведение} */
    public static PlantRule vanilla() {
        return new PlantRule(GrowthRule.passthrough(), GrowthRule.passthrough());
    }
}