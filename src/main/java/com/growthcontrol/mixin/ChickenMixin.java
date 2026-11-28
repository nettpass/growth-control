package com.growthcontrol.mixin;

import com.growthcontrol.config.AnimalGrowthConfigManager;
import com.growthcontrol.core.AnimalRule;
import com.growthcontrol.core.GrowthRule;
import com.growthcontrol.core.Log;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.animal.Chicken;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Управляет частотой появления яиц у кур.
 *
 * <p>Ванильный {@code Chicken#aiStep} изменяет поле {@code eggTime}:
 * <ul>
 *   <li>уменьшает его на единицу каждый тик — обратный отсчёт до яйца;</li>
 *   <li>сбрасывает в случайное значение {@code 6000..12000} после появления яйца.</li>
 * </ul>
 *
 * <p>Оба изменения перехватываются, но масштабируются по-разному, потому что
 * таймер считает вниз: уменьшение <b>умножается</b> на скорость, а сброс
 * <b>делится</b> на неё. Иначе ускорение давало бы обратный эффект.
 *
 * <p>Скорость {@code 2.0} — яйца вдвое чаще, {@code 0.5} — вдвое реже,
 * {@code 0} — куры перестают нестись.
 */
@Mixin(Chicken.class)
public abstract class ChickenMixin {

    /** Накопленная дробная часть изменения таймера. */
    @Unique
    private double growthcontrol$eggRemainder;

    /**
     * Масштабирует изменение таймера яйца.
     *
     * @param self  курица
     * @param value значение, которое записала бы ваниль
     */
    @Redirect(
            method = "aiStep",
            at = @At(value = "FIELD",
                    target = "Lnet/minecraft/world/entity/animal/Chicken;eggTime:I",
                    opcode = 181))
    private void growthcontrol$scaleEggTimer(Chicken self, int value) {
        if (!AnimalGrowthConfigManager.controlEggLay()) {
            self.eggTime = value;
            return;
        }

        GrowthRule speed;
        try {
            ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(self.getType());
            if (id == null) {
                self.eggTime = value;
                return;
            }
            AnimalRule rule = AnimalGrowthConfigManager.ruleFor(id);
            speed = rule == null ? null : rule.eggLay();
        } catch (Exception e) {
            Log.warn("Ошибка при обработке таймера яйца: " + e.getMessage());
            self.eggTime = value;
            return;
        }

        if (speed == null || !speed.enabled() || speed.isVanilla()) {
            self.eggTime = value;
            return;
        }
        if (speed.isBlocked()) {
            // Курица не несётся: держим таймер положительным и неизменным.
            int current = self.eggTime;
            self.eggTime = Math.max(current, 1);
            return;
        }
        if (!speed.passesGate(self.getRandom())) {
            return;
        }

        int current = self.eggTime;
        int vanillaDelta = value - current;
        if (vanillaDelta == 0) {
            self.eggTime = value;
            return;
        }

        double scaledDelta;
        if (vanillaDelta < 0) {
            // Обратный отсчёт: ускоряем уменьшение.
            scaledDelta = vanillaDelta * speed.speed();
        } else {
            // Сброс после яйца: ускоряем за счёт меньшей паузы.
            scaledDelta = vanillaDelta / speed.speed();
        }

        this.growthcontrol$eggRemainder += scaledDelta;
        int whole = (int) this.growthcontrol$eggRemainder;
        this.growthcontrol$eggRemainder -= whole;

        // Таймер не должен уйти в ноль или отрицательные значения раньше времени.
        self.eggTime = Math.max(current + whole, 1);
    }
}