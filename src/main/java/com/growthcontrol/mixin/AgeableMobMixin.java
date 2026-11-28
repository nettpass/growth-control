package com.growthcontrol.mixin;

import com.growthcontrol.config.AnimalGrowthConfigManager;
import com.growthcontrol.core.AnimalRule;
import com.growthcontrol.core.GrowthRule;
import com.growthcontrol.core.Log;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.AgeableMob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Управляет скоростью взросления детёнышей и кулдауном размножения.
 *
 * <p>Ванильный {@code AgeableMob#aiStep} каждый тик сдвигает возраст на единицу
 * к нулю: у детёнышей возраст отрицательный и растёт до нуля, у взрослых после
 * размножения он положительный и убывает. Оба сдвига выполняются вызовом
 * {@code setAge(int)}, который перехватывается и заменяется собственной логикой.
 *
 * <p>Разделение правил:
 * <ul>
 *   <li>{@code age < 0} — детёныш, применяется {@code baby_speed};</li>
 *   <li>{@code age > 0} — ожидание после размножения, применяется {@code breeding_speed}.</li>
 * </ul>
 *
 * <p>Дробные скорости поддерживаются накопителем: {@code 0.5} даёт один тик
 * взросления за два тика игры, {@code 3.0} — три тика за один, {@code 0}
 * полностью замораживает возраст.
 */
@Mixin(AgeableMob.class)
public abstract class AgeableMobMixin {

    /** Накопленная дробная часть изменения возраста. */
    @Unique
    private double growthcontrol$ageRemainder;

    /**
     * Заменяет ванильный сдвиг возраста на сдвиг с учётом множителя скорости.
     *
     * @param self   животное, у которого меняется возраст
     * @param newAge возраст, который выставила бы ваниль
     */
    @Redirect(
            method = "aiStep",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/AgeableMob;setAge(I)V"))
    private void growthcontrol$scaleAgeing(AgeableMob self, int newAge) {
        int currentAge;
        try {
            currentAge = self.getAge();
        } catch (Exception e) {
            self.setAge(newAge);
            return;
        }

        if (self.level().isClientSide || !AnimalGrowthConfigManager.enabled()
                || currentAge == 0 || newAge == currentAge) {
            self.setAge(newAge);
            return;
        }

        GrowthRule growth;
        try {
            growth = resolveRule(self, currentAge);
        } catch (Exception e) {
            Log.warn("Ошибка при получении правила роста животного: " + e.getMessage());
            self.setAge(newAge);
            return;
        }
        if (growth == null || !growth.enabled() || growth.isVanilla()) {
            self.setAge(newAge);
            return;
        }

        if (growth.isBlocked()) {
            // Полная заморозка: возраст остаётся прежним.
            self.setAge(currentAge);
            return;
        }
        if (!growth.passesGate(self.getRandom())) {
            // Вероятностный фильтр не пройден — тик роста пропускается.
            self.setAge(currentAge);
            return;
        }

        // Направление сдвига определяем по ванильному переходу.
        int direction = newAge > currentAge ? 1 : -1;
        this.growthcontrol$ageRemainder += direction * growth.speed();

        int whole = (int) this.growthcontrol$ageRemainder;
        if (whole == 0) {
            // Целого тика ещё не накопилось — возраст не меняется.
            self.setAge(currentAge);
            return;
        }
        this.growthcontrol$ageRemainder -= whole;

        int target = currentAge + whole;
        // Возраст не должен перескочить ноль в противоположную сторону.
        if ((currentAge < 0 && target > 0) || (currentAge > 0 && target < 0)) {
            target = 0;
            this.growthcontrol$ageRemainder = 0.0;
        }
        self.setAge(target);
    }

    /**
     * Подбирает правило: для детёнышей — взросление, для взрослых — кулдаун размножения.
     *
     * @return правило либо {@code null}, если управление отключено
     */
    @Unique
    private GrowthRule resolveRule(AgeableMob self, int currentAge) {
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(self.getType());
        if (id == null) {
            return null;
        }
        AnimalRule rule = AnimalGrowthConfigManager.ruleFor(id);
        if (rule == null) {
            return null;
        }
        if (currentAge < 0) {
            return AnimalGrowthConfigManager.controlBabyGrowth() ? rule.babyGrowth() : null;
        }
        return AnimalGrowthConfigManager.controlBreedingCooldown() ? rule.breedingCooldown() : null;
    }
}