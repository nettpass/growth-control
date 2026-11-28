package com.growthcontrol.core;

import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.BambooSaplingBlock;
import net.minecraft.world.level.block.BambooStalkBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.ChorusFlowerBlock;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.GrowingPlantBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Определяет, является ли блок растением, к которому применимы правила роста.
 *
 * <p>Классификация нужна, потому что случайный тик есть и у неживых блоков
 * (влажная почва, лёд, руда, медные блоки), и управлять их поведением нельзя.
 *
 * <p>Результат кэшируется по блоку: проверка выполняется один раз на тип блока,
 * а не на каждый случайный тик. Кэш очищается при перезагрузке конфигурации.
 */
public final class PlantClassifier {

    private static final Map<Block, Boolean> CACHE = new ConcurrentHashMap<>();

    private PlantClassifier() {}

    /** Очищает кэш классификации. Вызывается при перезагрузке конфигурации. */
    public static void invalidateCache() {
        CACHE.clear();
    }

    /**
     * Проверяет, является ли блок растением.
     *
     * @param state состояние блока
     * @return true, если рост блока можно регулировать
     */
    public static boolean isPlant(BlockState state) {
        if (state == null) {
            return false;
        }
        Block block = state.getBlock();
        Boolean cached = CACHE.get(block);
        if (cached != null) {
            return cached;
        }
        boolean result = classify(block, state);
        CACHE.put(block, result);
        return result;
    }

    private static boolean classify(Block block, BlockState state) {
        try {
            if (block instanceof BonemealableBlock) {
                return true;
            }
            if (state.is(BlockTags.CROPS) || state.is(BlockTags.SAPLINGS) || state.is(BlockTags.FLOWERS)) {
                return true;
            }
            return block instanceof BushBlock
                    || block instanceof CropBlock
                    || block instanceof GrowingPlantBlock
                    || block instanceof StemBlock
                    || block instanceof SugarCaneBlock
                    || block instanceof CactusBlock
                    || block instanceof NetherWartBlock
                    || block instanceof ChorusFlowerBlock
                    || block instanceof BambooStalkBlock
                    || block instanceof BambooSaplingBlock
                    || block instanceof CocoaBlock
                    || block instanceof VineBlock;
        } catch (Exception e) {
            return false;
        }
    }
}