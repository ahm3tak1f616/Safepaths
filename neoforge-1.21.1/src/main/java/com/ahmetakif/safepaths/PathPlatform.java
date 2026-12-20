package com.ahmetakif.safepaths;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.fml.ModList;

final class PathPlatform {
    private PathPlatform() {}
    private static final ResourceLocation SPEED_ID = id("safepaths", "path_speed");
    private static final ResourceLocation TRMT_SPEED_ID = id("trmt", "path_speed_buff");
    static final ResourceLocation TRMT_LIGHTNESS_ID = id("trmt", "lightness");

    static ResourceLocation id(String namespace, String path) {
        return ResourceLocation.fromNamespaceAndPath(namespace, path);
    }

    static boolean isModLoaded(String id) { return ModList.get().isLoaded(id); }
    static boolean hasMobEffect(LivingEntity entity, ResourceLocation id) {
        return BuiltInRegistries.MOB_EFFECT.getHolder(id).map(entity::hasEffect).orElse(false);
    }
    static Block shortGrassBlock() { return Blocks.SHORT_GRASS; }
    static AttributeModifier speedModifier(AttributeInstance attribute) { return attribute.getModifier(SPEED_ID); }
    static void removeSpeedModifier(AttributeInstance attribute) { attribute.removeModifier(SPEED_ID); }
    static AttributeModifier trmtSpeedModifier(AttributeInstance attribute) { return attribute.getModifier(TRMT_SPEED_ID); }
    static void removeTrmtSpeedModifier(AttributeInstance attribute) { attribute.removeModifier(TRMT_SPEED_ID); }
    static void addTrmtSpeedModifier(AttributeInstance attribute, double multiplier) {
        attribute.removeModifier(TRMT_SPEED_ID);
        attribute.addTransientModifier(new AttributeModifier(TRMT_SPEED_ID, multiplier,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }
    static double amount(AttributeModifier modifier) { return modifier.amount(); }
    static void addSpeedModifier(AttributeInstance attribute, double multiplier) {
        attribute.addTransientModifier(new AttributeModifier(SPEED_ID, multiplier,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }
}
