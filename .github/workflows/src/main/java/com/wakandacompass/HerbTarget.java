package com.wakandacompass;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;

/** Identificadores do bloco alvo e do item bussola, e utilitarios de comparacao. */
public final class HerbTarget {
    public static final ResourceLocation BLOCK_ID = new ResourceLocation("palladium", "heart_shaped_herb");
    public static final ResourceLocation COMPASS_ID = new ResourceLocation("kubejs", "wakanda_compass");

    @Nullable
    private static Block cachedBlock;

    private HerbTarget() {
    }

    /** Retorna o bloco alvo, ou null se o Palladium/addon nao estiver instalado. */
    @Nullable
    public static Block block() {
        if (cachedBlock == null && ForgeRegistries.BLOCKS.containsKey(BLOCK_ID)) {
            cachedBlock = ForgeRegistries.BLOCKS.getValue(BLOCK_ID);
        }
        return cachedBlock;
    }

    public static boolean isTarget(BlockState state) {
        Block target = block();
        return target != null && state.is(target);
    }

    public static boolean isCompass(ItemStack stack) {
        return !stack.isEmpty() && COMPASS_ID.equals(ForgeRegistries.ITEMS.getKey(stack.getItem()));
    }

    public static void resetCache() {
        cachedBlock = null;
    }
}
