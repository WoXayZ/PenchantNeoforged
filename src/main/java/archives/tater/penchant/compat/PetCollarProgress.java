package archives.tater.penchant.compat;

import archives.tater.penchant.Penchant;
import archives.tater.penchant.component.EnchantmentProgress;
import archives.tater.penchant.network.EnchantmentLevelUpPayload;
import archives.tater.penchant.registry.PenchantEnchantmentTags;
import archives.tater.penchant.util.PenchantmentHelper;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;

import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.lang.reflect.Method;
import java.util.Map;

/**
 * Collar enchantments are copied onto the pet and the tag is consumed, so they never lose durability
 * and never pass through Penchant's item progress. A pet attack or a hit taken by the pet grants
 * one point, stored on the pet. When a collar is taken back, the mod rebuilds it from the pet's
 * enchantment levels, so the new levels come back with the collar.
 */
public final class PetCollarProgress {
    private static final String PROGRESS_TAG = "PenchantCollarProgress";

    private static final boolean REDOMESTICATE = ModList.get().isLoaded("redomesticate");
    private static final Method GET_ENCHANTS = method("com.evandev.redomesticate.util.TameableUtils", "getEnchants", LivingEntity.class);
    private static final Method ADD_ENCHANT = method("com.evandev.redomesticate.util.TameableUtils", "addEnchant", LivingEntity.class, ItemEnchantments.class);
    private static final Method GET_OWNER = method("com.evandev.redomesticate.util.TameableUtils", "getOwnerOf", net.minecraft.world.entity.Entity.class);
    private static final Method HAS_COLLAR = method("com.evandev.redomesticate.util.TameableUtils", "hasCollar", LivingEntity.class);

    private PetCollarProgress() {}

    public static void onLivingDamage(LivingDamageEvent.Post event) {
        if (!REDOMESTICATE || GET_ENCHANTS == null) return;
        if (event.getEntity() instanceof LivingEntity hurt)
            grant(hurt);
        if (event.getSource().getEntity() instanceof LivingEntity attacker && attacker != event.getEntity())
            grant(attacker);
    }

    private static void grant(LivingEntity pet) {
        if (pet.level().isClientSide() || !hasCollar(pet)) return;
        var enchants = enchants(pet);
        if (enchants == null || enchants.isEmpty()) return;

        var owner = owner(pet);
        var lookup = pet.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        var levels = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        var progressTag = progressTag(pet);
        boolean leveled = false;

        for (var entry : enchants.entrySet()) {
            var id = entry.getKey() instanceof ResourceLocation location ? location : ResourceLocation.parse(entry.getKey().toString());
            var holder = lookup.get(net.minecraft.resources.ResourceKey.create(Registries.ENCHANTMENT, id)).orElse(null);
            if (holder == null) continue;
            int level = entry.getValue();
            levels.set(holder, level);
            if (holder.is(PenchantEnchantmentTags.NO_LEVELING)) continue;

            int next = progressTag.getInt(entry.getKey().toString()) + 1;
            while (level < PenchantmentHelper.getMaxLevel(holder)) {
                int cost = EnchantmentProgress.getMaxProgress(holder, level, collarSample());
                if (next < cost) break;
                next -= cost;
                level++;
                leveled = true;
                if (owner instanceof ServerPlayer player) {
                    var named = collarSample();
                    named.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, pet.getDisplayName());
                    PacketDistributor.sendToPlayer(player, new EnchantmentLevelUpPayload(named, holder, level));
                }
            }
            if (level >= PenchantmentHelper.getMaxLevel(holder)) next = 0;
            levels.set(holder, level);
            progressTag.putInt(entry.getKey().toString(), next);
        }

        pet.getPersistentData().put(PROGRESS_TAG, progressTag);
        if (!leveled) return;
        writeEnchants(pet, levels.toImmutable());
        if (owner instanceof ServerPlayer player) {
            player.level().playSound(null, pet.getX(), pet.getY(), pet.getZ(), net.minecraft.sounds.SoundEvents.ENCHANTMENT_TABLE_USE, pet.getSoundSource(), 1, 1);
        }
    }

    /** Collar tags have no durability, so the cost uses the same floor of 1 as other undamageable gear. */
    private static ItemStack collarSample() {
        return new ItemStack(Items.NAME_TAG);
    }

    private static CompoundTag progressTag(LivingEntity pet) {
        var data = pet.getPersistentData();
        return data.contains(PROGRESS_TAG) ? data.getCompound(PROGRESS_TAG).copy() : new CompoundTag();
    }

    @SuppressWarnings("unchecked")
    private static Map<ResourceLocation, Integer> enchants(LivingEntity pet) {
        try {
            return (Map<ResourceLocation, Integer>) GET_ENCHANTS.invoke(null, pet);
        } catch (ReflectiveOperationException e) {
            Penchant.LOGGER.warn("Could not read pet collar enchantments", e);
            return null;
        }
    }

    private static void writeEnchants(LivingEntity pet, ItemEnchantments enchantments) {
        try {
            ADD_ENCHANT.invoke(null, pet, enchantments);
        } catch (ReflectiveOperationException e) {
            Penchant.LOGGER.warn("Could not write pet collar enchantments", e);
        }
    }

    private static boolean hasCollar(LivingEntity pet) {
        try {
            return HAS_COLLAR != null && Boolean.TRUE.equals(HAS_COLLAR.invoke(null, pet));
        } catch (ReflectiveOperationException e) {
            return pet instanceof TamableAnimal;
        }
    }

    private static LivingEntity owner(LivingEntity pet) {
        try {
            var owner = GET_OWNER.invoke(null, pet);
            return owner instanceof LivingEntity living ? living : null;
        } catch (ReflectiveOperationException e) {
            return pet instanceof TamableAnimal tamable && tamable.getOwner() instanceof LivingEntity living ? living : null;
        }
    }

    private static Method method(String className, String name, Class<?>... parameters) {
        if (!REDOMESTICATE) return null;
        try {
            return Class.forName(className).getMethod(name, parameters);
        } catch (ReflectiveOperationException e) {
            Penchant.LOGGER.warn("Pet collar compat could not find {} {}", className, name);
            return null;
        }
    }
}
