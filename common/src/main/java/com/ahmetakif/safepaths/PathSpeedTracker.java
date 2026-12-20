package com.ahmetakif.safepaths;

import com.ahmetakif.safepaths.compat.TRMTCompat;
import com.ahmetakif.safepaths.config.PathConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.Map;
import java.util.WeakHashMap;

final class PathSpeedTracker {
    private static final class RoadContact {
        long tick;
        double speed;

        RoadContact(long tick, double speed) {
            this.tick = tick;
            this.speed = speed;
        }
    }

    private static final Map<Entity, RoadContact> LAST_PATH_TICKS = new WeakHashMap<>();
    private static final ThreadLocal<BlockPos.MutableBlockPos> SCAN_POS = ThreadLocal.withInitial(BlockPos.MutableBlockPos::new);

    private PathSpeedTracker() {}

    static void clearEntity(LivingEntity entity) {
        LAST_PATH_TICKS.remove(entity);
        AttributeInstance attribute = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (attribute != null && PathPlatform.speedModifier(attribute) != null) {
            PathPlatform.removeSpeedModifier(attribute);
        }
        if (PathCreationEvent.isTrmtLoaded()) {
            TRMTCompat.clearEntity(entity);
        }
    }

    private static boolean isSpeedBlocked(LivingEntity livingEntity) {
        return !PathConfig.ENABLE_SPEED_BOOST.get()
                || livingEntity.getType().is(PathCreationEvent.NO_SPEED_BOOST)
                || livingEntity.isInWaterOrBubble()
                || livingEntity.isInLava()
                || livingEntity.isFallFlying()
                || (livingEntity instanceof Player player && (player.getAbilities().flying || player.isSpectator()))
                || livingEntity.fallDistance >= 3.5F;
    }

    private static void applyModifier(AttributeInstance attribute, AttributeModifier existing, double multiplier) {
        if (multiplier > 0.0 && Double.isFinite(multiplier)) {
            if (existing == null || Math.abs(PathPlatform.amount(existing) - multiplier) > 0.0001) {
                if (existing != null) {
                    PathPlatform.removeSpeedModifier(attribute);
                }
                PathPlatform.addSpeedModifier(attribute, multiplier);
            }
        } else if (existing != null) {
            PathPlatform.removeSpeedModifier(attribute);
        }
    }

    private static boolean isExplicitZeroTrmtOverride(ServerLevel level, BlockPos posBelow, BlockState stateBelow) {
        return TRMTCompat.isErodedBlock(stateBelow)
                && PathRuleCache.isSpeedOnly(stateBelow.getBlock())
                && PathRuleCache.knownRoadSpeedMultiplier(level, posBelow, stateBelow) == 0.0;
    }

    static void sync(LivingEntity livingEntity, ServerLevel level, BlockPos posBelow, BlockState stateBelow, long currentTick) {
        AttributeInstance attribute = livingEntity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (attribute == null) {
            return;
        }

        boolean trmt = PathCreationEvent.isTrmtLoaded();
        if (trmt && livingEntity.isPassenger()) {
            LAST_PATH_TICKS.remove(livingEntity);
            if (PathPlatform.speedModifier(attribute) != null) {
                PathPlatform.removeSpeedModifier(attribute);
            }
            if (PathPlatform.trmtSpeedModifier(attribute) != null) {
                PathPlatform.removeTrmtSpeedModifier(attribute);
            }
            TRMTCompat.clearEntity(livingEntity);
            return;
        }

        if (isSpeedBlocked(livingEntity)) {
            LAST_PATH_TICKS.remove(livingEntity);
            if (PathPlatform.speedModifier(attribute) != null) {
                PathPlatform.removeSpeedModifier(attribute);
            }
            if (trmt) {
                AttributeModifier trmtMod = PathPlatform.trmtSpeedModifier(attribute);
                TRMTCompat.clearBuff(livingEntity, trmtMod, () -> PathPlatform.removeTrmtSpeedModifier(attribute));
            }
            return;
        }

        double contactSpeed = PathRuleCache.isPathBlock(stateBelow)
                ? PathRuleCache.knownRoadSpeedMultiplier(level, posBelow, stateBelow)
                : speedOnOrNearPath(livingEntity, level, posBelow);
        RoadContact lastContact;
        if (!Double.isNaN(contactSpeed)) {
            lastContact = LAST_PATH_TICKS.get(livingEntity);
            if (lastContact == null) {
                lastContact = new RoadContact(currentTick, contactSpeed);
                LAST_PATH_TICKS.put(livingEntity, lastContact);
            } else {
                lastContact.tick = currentTick;
                lastContact.speed = contactSpeed;
            }
        } else {
            lastContact = LAST_PATH_TICKS.get(livingEntity);
        }

        double multiplier = lastContact == null ? 0.0 : lastContact.speed;
        boolean shouldBoost = lastContact != null && currentTick - lastContact.tick <= 15
                && Double.isFinite(multiplier) && multiplier > 0.0;
        AttributeModifier existing = PathPlatform.speedModifier(attribute);

        if (!trmt) {
            applyModifier(attribute, existing, shouldBoost ? multiplier : 0.0);
            return;
        }

        boolean explicitZeroOverride = !Double.isNaN(contactSpeed) && contactSpeed == 0.0
                && PathRuleCache.isSpeedOnly(stateBelow.getBlock()) && TRMTCompat.isErodedBlock(stateBelow);
        AttributeModifier trmtMod = PathPlatform.trmtSpeedModifier(attribute);

        if (explicitZeroOverride) {
            if (existing != null) {
                PathPlatform.removeSpeedModifier(attribute);
            }
            TRMTCompat.clearBuff(livingEntity, trmtMod, () -> PathPlatform.removeTrmtSpeedModifier(attribute));
            return;
        }

        if (TRMTCompat.isManagedCarrier(livingEntity)) {
            double trmtSpeed = trmtMod == null ? 0.0 : PathPlatform.amount(trmtMod);
            if (trmtSpeed > 0.0) {
                TRMTCompat.clearEntity(livingEntity);
                if (shouldBoost && multiplier > trmtSpeed + 0.0001) {
                    TRMTCompat.clearBuff(livingEntity, trmtMod, () -> PathPlatform.removeTrmtSpeedModifier(attribute));
                    applyModifier(attribute, existing, multiplier);
                } else if (existing != null) {
                    PathPlatform.removeSpeedModifier(attribute);
                }
            } else {
                double combinedSpeed = TRMTCompat.erodedRoadSpeed(livingEntity, level, posBelow, stateBelow,
                        (p, s) -> PathCreationEvent.isPositiveRoadBlock(level, p, s));
                double best = Math.max(shouldBoost ? multiplier : 0.0, combinedSpeed);
                if (best > 0.0) {
                    applyModifier(attribute, existing, best);
                } else if (existing != null) {
                    PathPlatform.removeSpeedModifier(attribute);
                    TRMTCompat.refreshPlayerBuff(livingEntity);
                }
            }
            return;
        }

        double trmtModSpeed = trmtMod == null ? 0.0 : PathPlatform.amount(trmtMod);
        double trmtSpeed = TRMTCompat.erodedRoadSpeed(livingEntity, level, posBelow, stateBelow,
                (p, s) -> PathCreationEvent.isPositiveRoadBlock(level, p, s));
        double roadSpeed = shouldBoost ? multiplier : 0.0;
        if (trmtMod != null && trmtModSpeed >= roadSpeed - 0.0001 && trmtModSpeed >= trmtSpeed - 0.0001) {
            if (existing != null) {
                PathPlatform.removeSpeedModifier(attribute);
            }
            return;
        }
        if (trmtMod != null) {
            TRMTCompat.clearBuff(livingEntity, trmtMod, () -> PathPlatform.removeTrmtSpeedModifier(attribute));
        }
        applyModifier(attribute, existing, Math.max(roadSpeed, trmtSpeed));
    }

    static void reconcilePlayers(ServerLevel level) {
        for (ServerPlayer player : level.players()) {
            Entity vehicle = player.getVehicle();
            LivingEntity carrier;
            if (vehicle == null) {
                carrier = player;
            } else if (vehicle instanceof LivingEntity mount && mount.getControllingPassenger() == player) {
                carrier = mount;
            } else {
                continue;
            }
            AttributeInstance attribute = carrier.getAttribute(Attributes.MOVEMENT_SPEED);
            if (attribute == null) {
                continue;
            }
            AttributeModifier trmtMod = PathPlatform.trmtSpeedModifier(attribute);
            AttributeModifier spMod = PathPlatform.speedModifier(attribute);
            if (isSpeedBlocked(carrier)) {
                if (spMod != null) {
                    PathPlatform.removeSpeedModifier(attribute);
                }
                if (trmtMod != null) {
                    TRMTCompat.clearBuff(carrier, trmtMod, () -> PathPlatform.removeTrmtSpeedModifier(attribute));
                }
            } else if (trmtMod != null) {
                BlockPos posBelow = carrier.getOnPos();
                if (isExplicitZeroTrmtOverride(level, posBelow, level.getBlockState(posBelow))) {
                    if (spMod != null) {
                        PathPlatform.removeSpeedModifier(attribute);
                    }
                    TRMTCompat.clearBuff(carrier, trmtMod, () -> PathPlatform.removeTrmtSpeedModifier(attribute));
                } else if (spMod != null) {
                    if (PathPlatform.amount(spMod) > PathPlatform.amount(trmtMod) + 0.0001) {
                        TRMTCompat.clearBuff(carrier, trmtMod, () -> PathPlatform.removeTrmtSpeedModifier(attribute));
                    } else {
                        PathPlatform.removeSpeedModifier(attribute);
                    }
                }
            }
        }
    }

    private static double speedOnOrNearPath(LivingEntity entity, ServerLevel level, BlockPos checkedPos) {
        AABB box = entity.getBoundingBox();
        int minX = Mth.floor(box.minX);
        int maxX = Mth.floor(box.maxX);
        int minZ = Mth.floor(box.minZ);
        int maxZ = Mth.floor(box.maxZ);
        int minY = Mth.floor(box.minY - 1.0);
        int maxY = Mth.floor(box.minY - 0.05);

        int checkedX = checkedPos.getX();
        int checkedY = checkedPos.getY();
        int checkedZ = checkedPos.getZ();

        double speed = Double.NaN;
        BlockPos.MutableBlockPos mpos = SCAN_POS.get();
        for (int y = maxY; y >= minY; y--) {
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    if (x == checkedX && y == checkedY && z == checkedZ) {
                        continue;
                    }
                    mpos.set(x, y, z);
                    if (!level.isLoaded(mpos)) {
                        continue;
                    }
                    BlockState candidateState = level.getBlockState(mpos);
                    if (PathRuleCache.isPathBlock(candidateState)) {
                        double candidate = PathRuleCache.knownRoadSpeedMultiplier(level, mpos, candidateState);
                        speed = Double.isNaN(speed) ? candidate : Math.max(speed, candidate);
                    }
                }
            }
        }
        return speed;
    }

    static void unloadLevel(LevelAccessor accessor) {
        LAST_PATH_TICKS.entrySet().removeIf(entry -> entry.getKey().level() == accessor || entry.getKey().isRemoved());
        if (PathCreationEvent.isTrmtLoaded()) {
            TRMTCompat.unloadLevel(accessor);
        }
    }

    static void clearAll() {
        LAST_PATH_TICKS.clear();
        if (PathCreationEvent.isTrmtLoaded()) {
            TRMTCompat.clearAll();
        }
    }
}
