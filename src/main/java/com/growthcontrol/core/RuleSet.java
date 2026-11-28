package com.growthcontrol.core;

import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BinaryOperator;

/**
 * Набор правил с каскадным разрешением по трём уровням приоритета.
 *
 * <p>Порядок поиска: точное правило → правило мода → правило по умолчанию.
 * Компоненты правила могут быть {@code null} («унаследовать»), поэтому итоговое
 * правило собирается послойно: незаданные поля берутся из слоя ниже. Например,
 * если для мода задано {@code speed = 2.0}, а для конкретного растения — только
 * {@code bonemeal_speed = 0.5}, то рост будет удвоен, а костная мука замедлена.
 *
 * <p>Класс неизменяем после {@link Builder#build()} и безопасен для параллельного чтения.
 *
 * @param <T> тип правила
 */
public final class RuleSet<T> {

    private final Map<ResourceLocation, T> exact;
    private final Map<String, T> namespaces;
    private final T fallback;
    private final BinaryOperator<T> merge;

    private RuleSet(Map<ResourceLocation, T> exact, Map<String, T> namespaces, T fallback,
                    BinaryOperator<T> merge) {
        this.exact = Map.copyOf(exact);
        this.namespaces = Map.copyOf(namespaces);
        this.fallback = fallback;
        this.merge = merge;
    }

    /** {@return правило по умолчанию} */
    public T fallback() {
        return fallback;
    }

    /** {@return число точных правил} */
    public int exactCount() {
        return exact.size();
    }

    /** {@return число правил пространств имён} */
    public int namespaceCount() {
        return namespaces.size();
    }

    /** {@return все точные правила; только для чтения и диагностики} */
    public Map<ResourceLocation, T> exactRules() {
        return exact;
    }

    /**
     * Собирает итоговое правило для идентификатора, объединяя слои.
     *
     * @param id идентификатор блока или сущности
     * @return итоговое правило; никогда не {@code null}
     */
    public T resolve(ResourceLocation id) {
        T result = fallback;
        T namespaceRule = namespaces.get(id.getNamespace());
        if (namespaceRule != null) {
            result = merge.apply(result, namespaceRule);
        }
        T exactRule = exact.get(id);
        if (exactRule != null) {
            result = merge.apply(result, exactRule);
        }
        return result;
    }

    /** {@return построитель набора} */
    public static <T> Builder<T> builder(BinaryOperator<T> merge) {
        return new Builder<>(merge);
    }

    /** Построитель {@link RuleSet}. */
    public static final class Builder<T> {
        private final Map<ResourceLocation, T> exact = new LinkedHashMap<>();
        private final Map<String, T> namespaces = new HashMap<>();
        private final BinaryOperator<T> merge;
        private T fallback;

        private Builder(BinaryOperator<T> merge) {
            this.merge = merge;
        }

        /** Добавляет точное правило. */
        public Builder<T> exact(ResourceLocation id, T rule) {
            this.exact.put(id, rule);
            return this;
        }

        /** Добавляет правило для всего пространства имён. */
        public Builder<T> namespace(String namespace, T rule) {
            this.namespaces.put(namespace, rule);
            return this;
        }

        /** Задаёт правило по умолчанию. */
        public Builder<T> fallback(T rule) {
            this.fallback = rule;
            return this;
        }

        public RuleSet<T> build() {
            if (fallback == null) {
                throw new IllegalStateException("Правило по умолчанию не задано");
            }
            return new RuleSet<>(exact, namespaces, fallback, merge);
        }
    }
}