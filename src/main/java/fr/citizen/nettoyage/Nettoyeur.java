package fr.citizen.nettoyage;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;

import java.util.ArrayList;
import java.util.List;

public final class Nettoyeur {

    /** Tag d'entité pour qu'un admin protège une entité précise : /tag @e[...] add citizen_garder */
    public static final String TAG_GARDER = "citizen_garder";

    private Nettoyeur() {}

    public static class Resultat {
        public int items;
        public int itemsProteges;
        public int fleches;
        public int orbes;
        public int monstres;

        public int total() {
            return items + fleches + orbes + monstres;
        }
    }

    public static Resultat nettoyer(MinecraftServer server, NettoyageConfig config, boolean itemsSeulement) {
        Resultat res = new Resultat();
        for (ServerLevel level : server.getAllLevels()) {
            List<Entity> aRetirer = new ArrayList<>();
            for (Entity e : level.getAllEntities()) {
                if (e == null || e.isRemoved() || e.getTags().contains(TAG_GARDER)) continue;

                if (e instanceof ItemEntity item) {
                    if (!config.nettoyage.items) continue;
                    if (estProtege(item.getItem(), config)) {
                        res.itemsProteges++;
                    } else {
                        aRetirer.add(e);
                        res.items++;
                    }
                    continue;
                }
                if (itemsSeulement) continue;

                if (e instanceof ExperienceOrb) {
                    if (config.nettoyage.orbesXp) {
                        aRetirer.add(e);
                        res.orbes++;
                    }
                } else if (e instanceof AbstractArrow && !(e instanceof ThrownTrident)) {
                    if (config.nettoyage.fleches && !e.isPassenger()) {
                        aRetirer.add(e);
                        res.fleches++;
                    }
                } else if (e instanceof Mob mob && e instanceof Enemy) {
                    if (config.nettoyage.monstres && monstreRetirable(mob, config)) {
                        aRetirer.add(e);
                        res.monstres++;
                    }
                }
            }
            for (Entity e : aRetirer) {
                e.discard();
            }
        }
        return res;
    }

    private static boolean monstreRetirable(Mob mob, NettoyageConfig config) {
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());
        if (!config.nettoyage.monstresMods.contains(id.getNamespace())) return false;
        if (config.nettoyage.monstresExclus.contains(id.toString())) return false;
        if (mob.hasCustomName() || mob.isPersistenceRequired() || mob.requiresCustomPersistence()) return false;
        if (mob.isLeashed() || mob.isPassenger() || mob.isVehicle()) return false;
        if (mob instanceof OwnableEntity ownable && ownable.getOwnerUUID() != null) return false;
        // Même règle que le despawn naturel de Minecraft
        return mob.removeWhenFarAway(Double.MAX_VALUE);
    }

    public static boolean estProtege(ItemStack stack, NettoyageConfig config) {
        if (stack.isEmpty()) return false;
        NettoyageConfig.Protection p = config.protection;
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());

        for (String prefixe : p.prefixesMods) {
            if (!prefixe.isEmpty() && id.getNamespace().startsWith(prefixe)) return true;
        }
        if (p.items.contains(id.toString())) return true;
        if (p.itemsRenommes && stack.has(DataComponents.CUSTOM_NAME)) return true;
        if (p.itemsEnchantes && stack.isEnchanted()) return true;
        if (p.conteneursPleins) {
            ItemContainerContents contenu = stack.get(DataComponents.CONTAINER);
            if (contenu != null && !contenu.equals(ItemContainerContents.EMPTY)) return true;
            BundleContents sac = stack.get(DataComponents.BUNDLE_CONTENTS);
            if (sac != null && !sac.isEmpty()) return true;
        }
        return false;
    }
}
