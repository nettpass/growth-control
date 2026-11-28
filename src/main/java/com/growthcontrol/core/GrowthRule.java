package com.growthcontrol.core;

/**
 * Правило скорости роста.
 *
 * <p>Скорость задаётся двумя независимыми параметрами:
 * <ul>
 *   <li>{@link #speed()} — множитель относительно ванили, не ограничен сверху.
 *       Значения меньше {@code 1} замедляют рост, больше {@code 1} — ускоряют
 *       за счёт дополнительных попыток роста за тот же тик, {@code 0} останавливает
 *       рост полностью;</li>
 *   <li>{@link #gate()} — дополнительная вероятность {@code 0..1}, с которой рост
 *       вообще разрешён. Используется для тонкой настройки и для задания
 *       абсолютной вероятности через ключ {@code chance}.</li>
 * </ul>
 *
 * <p>Итоговая интенсивность роста равна {@code speed * gate} от ванильной:
 * для каждой попытки роста она выполняется с вероятностью {@code gate}, а число
 * попыток умножается на {@code speed}.
 */
public final class GrowthRule {

    /** Множитель, соответствующий ванильному поведению. */
    public static final double VANILLA_SPEED = 1.0;

    private final boolean enabled;
    private final double speed;
    private final double gate;
    private final boolean absoluteChance;

    private GrowthRule(boolean enabled, double speed, double gate, boolean absoluteChance) {
        this.enabled = enabled;
        this.speed = speed;
        this.gate = gate;
        this.absoluteChance = absoluteChance;
    }

    /** Правило «не вмешиваться»: ванильная скорость. */
    public static GrowthRule passthrough() {
        return new GrowthRule(true, VANILLA_SPEED, 1.0, false);
    }

    /** Полный запрет роста. */
    public static GrowthRule blocked() {
        return new GrowthRule(true, 0.0, 0.0, false);
    }

    /**
     * Правило по множителю скорости.
     *
     * @param speed множитель, где {@code 1.0} — ванильная скорость;
     *              отрицательные значения трактуются как {@code 0}
     */
    public static GrowthRule ofSpeed(double speed) {
        if (!Double.isFinite(speed) || speed <= 0.0) {
            return blocked();
        }
        return new GrowthRule(true, speed, 1.0, false);
    }

    /**
     * Правило по абсолютной вероятности роста за попытку.
     *
     * @param chance вероятность {@code 0..1}; приоритетнее {@code speed}
     */
    public static GrowthRule ofChance(double chance) {
        if (!Double.isFinite(chance) || chance <= 0.0) {
            return blocked();
        }
        return new GrowthRule(true, VANILLA_SPEED, Math.min(1.0, chance), true);
    }

    public boolean enabled() {
        return enabled;
    }

    /** {@return true, если вероятность задана абсолютно (ключ {@code chance})} */
    public boolean absoluteChance() {
        return absoluteChance;
    }

    /** {@return множитель скорости; может быть больше {@code 1}} */
    public double speed() {
        return speed;
    }

    /** {@return вероятность разрешения роста в диапазоне {@code 0..1}} */
    public double gate() {
        return gate;
    }

    /** {@return true, если рост полностью запрещён} */
    public boolean isBlocked() {
        return speed <= 0.0 || gate <= 0.0;
    }

    /** {@return true, если правило не меняет ванильное поведение} */
    public boolean isVanilla() {
        return enabled && speed == VANILLA_SPEED && gate >= 1.0;
    }

    /**
     * {@return число дополнительных попыток роста за тик}
     *
     * <p>Для скорости {@code 2.5} всегда добавляется одна попытка и ещё одна
     * с вероятностью {@code 0.5}, что в среднем даёт ровно {@code 1.5}
     * дополнительных попыток.
     *
     * @param random генератор случайных чисел
     */
    public int extraTicks(net.minecraft.util.RandomSource random) {
        if (!enabled || speed <= VANILLA_SPEED) {
            return 0;
        }
        double extra = speed - VANILLA_SPEED;
        int whole = (int) Math.floor(extra);
        double fraction = extra - whole;
        if (fraction > 0.0 && random.nextDouble() < fraction) {
            whole++;
        }
        return whole;
    }

    /**
     * Проверяет, разрешён ли рост в этом тике по параметру {@link #gate()}.
     *
     * @param random генератор случайных чисел
     * @return true, если попытка роста разрешена
     */
    public boolean passesGate(net.minecraft.util.RandomSource random) {
        if (!enabled || isBlocked()) {
            return false;
        }
        return gate >= 1.0 || random.nextDouble() < gate;
    }

    @Override
    public String toString() {
        if (isBlocked()) {
            return "рост запрещён";
        }
        StringBuilder builder = new StringBuilder("x").append(trim(speed));
        if (gate < 1.0) {
            builder.append(" (вероятность ").append(trim(gate)).append(')');
        }
        return builder.toString();
    }

    private static String trim(double value) {
        if (value == Math.floor(value) && Double.isFinite(value)) {
            return String.valueOf((long) value);
        }
        return String.valueOf(Math.round(value * 1000.0) / 1000.0);
    }
}