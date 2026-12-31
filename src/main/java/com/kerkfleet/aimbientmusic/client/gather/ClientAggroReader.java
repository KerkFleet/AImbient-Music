package com.kerkfleet.aimbientmusic.client.gather;

import com.kerkfleet.aimbientmusic.core.trigger.ToughMobRule;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;

/**
 * Reads client-synced aggro signals. No Mixins and no reflection.
 */
public final class ClientAggroReader {

    private ClientAggroReader() {
    }

    /**
     * Builds a counting sample from a scanned mob.
     *
     * @param player       local player
     * @param mob          scanned mob
     * @param entityTypeId registry id
     * @param lineOfSight  client-safe clip
     * @return sample
     */
    public static AggroMobSample read(
            Player player, Mob mob, String entityTypeId, boolean lineOfSight) {
        boolean alive = mob.isAlive() && !mob.isRemoved();
        boolean creeperSwelling = mob instanceof Creeper creeper && creeper.getSwellDir() > 0;
        boolean endermanCreepy = mob instanceof EnderMan enderman && enderman.isCreepy();
        boolean ghastCharging = mob instanceof Ghast ghast && ghast.isCharging();
        boolean blazeCharged = mob instanceof Blaze blaze && blaze.isOnFire();
        boolean guardianBeam = guardianBeamOnPlayer(player, mob);
        int peek = shulkerPeek(mob);
        boolean vexCharging = mob instanceof Vex vex && vex.isCharging();
        int slimeSize = mob instanceof Slime slime ? slime.getSize() : -1;
        boolean neutral = NeutralMobTable.isNeutral(entityTypeId);
        return new AggroMobSample(
                mob.getId(),
                entityTypeId,
                alive,
                lineOfSight,
                mob.isAggressive(),
                creeperSwelling,
                endermanCreepy,
                ghastCharging,
                blazeCharged,
                guardianBeam,
                peek,
                vexCharging,
                slimeSize,
                mob instanceof Enemy,
                neutral,
                fightingForPlayer(mob),
                tough(mob, entityTypeId));
    }

    /**
     * True when this scan should include the entity for combat counting.
     *
     * @param entity       nearby entity
     * @param entityTypeId registry id
     * @return true for Enemy mobs and table neutrals
     */
    public static boolean scannedCombatMob(Entity entity, String entityTypeId) {
        if (!(entity instanceof Mob)) {
            return false;
        }
        return entity instanceof Enemy || NeutralMobTable.isNeutral(entityTypeId);
    }

    /**
     * Attributes the player's last client-visible damage source to a mob.
     *
     * @param player local player
     * @return attacker, or {@code null}
     */
    public static Entity attackerEntity(Player player) {
        if (player == null) {
            return null;
        }
        DamageSource source = player.getLastDamageSource();
        if (source == null) {
            return null;
        }
        return resolveAttacker(source);
    }

    /**
     * Synthetic sample for a ghast that hit the player from outside the scan.
     *
     * @param ghastId ghast entity id
     * @return sample
     */
    public static AggroMobSample outsideGhast(int ghastId) {
        return new AggroMobSample(
                ghastId,
                "minecraft:ghast",
                true,
                false,
                false,
                false,
                false,
                false,
                false,
                false,
                -1,
                false,
                -1,
                true,
                false,
                false,
                ToughMobRule.isTough("minecraft:ghast", 10.0f, 0.0f));
    }

    static boolean tough(Mob mob, String entityTypeId) {
        if (mob == null) {
            return ToughMobRule.elite(entityTypeId);
        }
        try {
            EntityType<? extends LivingEntity> type = livingType(mob);
            if (!DefaultAttributes.hasSupplier(type)) {
                return ToughMobRule.elite(entityTypeId);
            }
            AttributeSupplier supplier = DefaultAttributes.getSupplier(type);
            float health = supplier.hasAttribute(Attributes.MAX_HEALTH)
                    ? (float) supplier.getBaseValue(Attributes.MAX_HEALTH)
                    : 0.0f;
            float armor = supplier.hasAttribute(Attributes.ARMOR)
                    ? (float) supplier.getBaseValue(Attributes.ARMOR)
                    : 0.0f;
            return ToughMobRule.isTough(entityTypeId, health, armor);
        } catch (RuntimeException e) {
            return ToughMobRule.elite(entityTypeId);
        }
    }

    private static EntityType<? extends LivingEntity> livingType(Mob mob) {
        return (EntityType<? extends LivingEntity>) mob.getType();
    }

    private static boolean guardianBeamOnPlayer(Player player, Mob mob) {
        if (!(mob instanceof Guardian guardian) || player == null) {
            return false;
        }
        LivingEntity target = guardian.getActiveAttackTarget();
        return target != null && target.getId() == player.getId();
    }

    private static int shulkerPeek(Mob mob) {
        if (!(mob instanceof Shulker shulker)) {
            return -1;
        }
        return shulker.getEntityData().get(Shulker.DATA_PEEK_ID).intValue();
    }

    private static boolean fightingForPlayer(Mob mob) {
        if (mob instanceof TamableAnimal tamable && tamable.isTame()) {
            return true;
        }
        return mob instanceof IronGolem golem && golem.isPlayerCreated();
    }

    private static Entity resolveAttacker(DamageSource source) {
        Entity direct = source.getDirectEntity();
        if (direct instanceof Projectile projectile) {
            Entity owner = projectile.getOwner();
            if (owner != null) {
                return owner;
            }
        }
        Entity cause = source.getEntity();
        if (cause != null) {
            return cause;
        }
        return direct;
    }
}
