package com.ahmetakif.safepaths;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.fml.ModList;
import java.util.UUID;

final class PathPlatform {
    private PathPlatform() {}
    private static final UUID SPEED_ID = UUID.fromString("c8b7f8e1-5e72-4d1a-8c3b-7f1a9e8d2c4e");
    private static final UUID TRMT_SPEED_ID = UUID.fromString("39251b3b-b47c-4be5-b962-1fe3efaf4136");
    static final ResourceLocation TRMT_LIGHTNESS_ID = id("trmt", "lightness");

    static ResourceLocation id(String namespace, String path) {
        return new ResourceLocation(namespace, path);
    }

    static boolean isModLoaded(String id) { return ModList.get().isLoaded(id); }
    static boolean hasMobEffect(LivingEntity entity, ResourceLocation id) {
        MobEffect effect = BuiltInRegistries.MOB_EFFECT.get(id);
        return effect != null && entity.hasEffect(effect);
    }
    static Block shortGrassBlock() { return Blocks.GRASS; }
    static AttributeModifier speedModifier(AttributeInstance attribute) { return attribute.getModifier(SPEED_ID); }
    static void removeSpeedModifier(AttributeInstance attribute) { attribute.removeModifier(SPEED_ID); }
    static AttributeModifier trmtSpeedModifier(AttributeInstance attribute) { return attribute.getModifier(TRMT_SPEED_ID); }
    static void removeTrmtSpeedModifier(AttributeInstance attribute) { attribute.removeModifier(TRMT_SPEED_ID); }
    static void addTrmtSpeedModifier(AttributeInstance attribute, double multiplier) {
        attribute.removeModifier(TRMT_SPEED_ID);
        attribute.addTransientModifier(new AttributeModifier(TRMT_SPEED_ID, "trmt:path_speed_buff", multiplier,
                AttributeModifier.Operation.MULTIPLY_TOTAL));
    }
    static double amount(AttributeModifier modifier) { return modifier.getAmount(); }
    static void addSpeedModifier(AttributeInstance attribute, double multiplier) {
        attribute.addTransientModifier(new AttributeModifier(SPEED_ID, "safepaths:path_speed", multiplier,
                AttributeModifier.Operation.MULTIPLY_TOTAL));
    }
}
