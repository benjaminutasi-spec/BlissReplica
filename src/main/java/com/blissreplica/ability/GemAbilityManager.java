package com.blissreplica.ability;

import com.blissreplica.BlissReplicaPlugin;
import com.blissreplica.data.PlayerGemData;
import com.blissreplica.gem.GemType;
import java.util.*;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.*;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

public class GemAbilityManager {
    private final BlissReplicaPlugin plugin;
    private final Map<UUID, Long> primaryCooldowns = new HashMap<>();
    private final Map<UUID, Long> secondaryCooldowns = new HashMap<>();

    public GemAbilityManager(BlissReplicaPlugin plugin) {
        this.plugin = plugin;
        startPassiveLoop();
    }

    private void startPassiveLoop() {
        new BukkitRunnable() {
            @Override
            public void run() {
                for (Player player : Bukkit.getOnlinePlayers()) {
                    PlayerGemData data = plugin.getOrCreate(player);
                    if (!data.canUsePassives()) continue;
                    applyPassive(player, data);
                }
            }
        }.runTaskTimer(plugin, 20L, 40L);
    }

    private void applyPassive(Player player, PlayerGemData data) {
        int dur = 100;
        int bonusAmp = data.energy() >= 10 ? 1 : 0;
        switch (data.gemType()) {
            case ASTRA -> {
                player.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, dur + 220, 0, true, false));
                if (data.tier() == 2) {
                    player.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, dur, 0, true, false));
                }
            }
            case FIRE -> {
                player.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, dur, 0, true, false));
                if (data.tier() == 2 && player.getFireTicks() > 0) {
                    player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, dur, 1, true, false));
                }
            }
            case FLUX -> player.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, dur, (data.tier() - 1) + bonusAmp, true, false));
            case LIFE -> {
                player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, dur, bonusAmp, true, false));
                player.addPotionEffect(new PotionEffect(PotionEffectType.SATURATION, dur, 0, true, false));
                player.removePotionEffect(PotionEffectType.WITHER);
            }
            case PUFF -> {
                player.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, dur, 0, true, false));
                if (data.tier() == 2) {
                    player.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, dur, 1, true, false));
                }
            }
            case SPEED -> player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, dur, (data.tier() - 1) + bonusAmp, true, false));
            case STRENGTH -> player.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, dur, bonusAmp, true, false));
            case WEALTH -> {
                player.addPotionEffect(new PotionEffect(PotionEffectType.LUCK, dur, (data.tier() - 1) + bonusAmp, true, false));
                if (data.tier() == 2) {
                    player.addPotionEffect(new PotionEffect(PotionEffectType.HERO_OF_THE_VILLAGE, dur, 0, true, false));
                }
            }
        }
    }

    public void trigger(Player player, PlayerGemData data, boolean secondary) {
        if (!data.canUseAbilities()) {
            player.sendActionBar(Component.text("Gem is " + GemType.energyStage(data.energy()) + " — abilities disabled."));
            return;
        }
        if (secondary && data.tier() < 2) {
            player.sendActionBar(Component.text("Tier 2 required for Main-Hand abilities!"));
            return;
        }

        Map<UUID, Long> map = secondary ? secondaryCooldowns : primaryCooldowns;
        long baseCd = plugin.getConfig().getInt(secondary ? "secondary-cooldown-seconds" : "primary-cooldown-seconds", secondary ? 35 : 15) * 1000L;
        if (data.energy() <= 4) baseCd = (long) (baseCd * 1.25);
        if (data.energy() >= 8) baseCd = (long) (baseCd * 0.85);

        long now = System.currentTimeMillis();
        long until = map.getOrDefault(player.getUniqueId(), 0L);
        if (now < until) {
            player.sendActionBar(Component.text((secondary ? "Tier 2" : "Tier 1") + " cooldown: " + ((until - now) / 1000L + 1) + "s"));
            return;
        }
        map.put(player.getUniqueId(), now + baseCd);

        double scale = (data.tier() == 2 ? 1.35 : 1.0) * (data.energy() >= 10 ? 1.2 : 1.0);
        if (secondary) {
            runSecondary(player, data, scale);
        } else {
            runPrimary(player, data, scale);
        }
    }

    private void runPrimary(Player player, PlayerGemData data, double scale) {
        switch (data.gemType()) {
            case ASTRA -> {
                // Astral daggers / phase blink
                Vector dir = player.getLocation().getDirection().normalize();
                for (int i = 0; i < 3; i++) {
                    Snowball dagger = player.launchProjectile(Snowball.class);
                    dagger.setVelocity(dir.clone().multiply(1.8).rotateAroundY((i - 1) * 0.14));
                }
                Location target = player.getLocation().add(dir.multiply(4.5));
                if (target.getBlock().isPassable() && target.clone().add(0, 1, 0).getBlock().isPassable()) {
                    player.teleport(target);
                    player.playSound(target, Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 1.25f);
                    player.getWorld().spawnParticle(Particle.PORTAL, target, 40, 0.4, 0.8, 0.4, 0.1);
                }
            }
            case FIRE -> {
                Fireball fb = player.launchProjectile(Fireball.class);
                fb.setYield((float) (2.0 * scale));
                fb.setIsIncendiary(true);
                player.playSound(player.getLocation(), Sound.ENTITY_BLAZE_SHOOT, 1f, 1f);
            }
            case FLUX -> {
                // Grounding + slow pulse
                for (Entity e : player.getNearbyEntities(6, 5, 6)) {
                    if (e instanceof LivingEntity target && isEnemy(player, data, target)) {
                        target.setVelocity(new Vector(0, -1.2, 0));
                        target.damage(5.0 * scale, player);
                        target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 70, 2));
                    }
                }
                player.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, player.getLocation().add(0, 1, 0), 50, 2, 1, 2, 0.1);
            }
            case LIFE -> {
                AttributeInstance maxAttr = player.getAttribute(Attribute.MAX_HEALTH);
                double max = maxAttr != null ? maxAttr.getValue() : 20.0;
                player.setHealth(Math.min(max, player.getHealth() + (6.0 * scale)));
                player.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, 200, data.tier()));
                player.getWorld().spawnParticle(Particle.HEART, player.getLocation().add(0, 1.5, 0), 14, 0.6, 0.6, 0.6, 0.05);
            }
            case PUFF -> {
                Vector dash = player.getLocation().getDirection().normalize().multiply(1.5 * scale);
                dash.setY(Math.max(0.8, dash.getY() + 0.6));
                player.setVelocity(dash);
                for (Entity e : player.getNearbyEntities(4, 3, 4)) {
                    if (e instanceof LivingEntity target && isEnemy(player, data, target)) {
                        target.damage(4.0 * scale, player);
                    }
                }
                player.playSound(player.getLocation(), Sound.ENTITY_WIND_CHARGE_WIND_BURST, 1f, 1f);
            }
            case SPEED -> {
                player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 160, 2));
                player.addPotionEffect(new PotionEffect(PotionEffectType.DOLPHINS_GRACE, 160, 0));
                player.getWorld().spawnParticle(Particle.CLOUD, player.getLocation(), 25, 0.5, 0.2, 0.5, 0.08);
            }
            case STRENGTH -> {
                for (Entity e : player.getNearbyEntities(4.5, 3, 4.5)) {
                    if (e instanceof LivingEntity target && isEnemy(player, data, target)) {
                        target.damage(7.0 * scale, player);
                        Vector kb = target.getLocation().toVector().subtract(player.getLocation().toVector()).normalize().multiply(1.15);
                        kb.setY(0.45);
                        target.setVelocity(kb);
                    }
                }
                player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_ATTACK_STRONG, 1f, 0.8f);
            }
            case WEALTH -> {
                player.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, 240, 2));
                player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 120, 0));
                player.giveExp((int) (20 * scale));
            }
        }
        player.sendActionBar(Component.text(data.gemType().displayName() + " Tier 1 Activated!"));
    }

    private void runSecondary(Player player, PlayerGemData data, double scale) {
        switch (data.gemType()) {
            case ASTRA -> {
                player.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, 140, 0));
                player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 140, 2));
                for (Entity e : player.getNearbyEntities(8, 5, 8)) {
                    if (e instanceof LivingEntity target && isEnemy(player, data, target)) {
                        target.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 140, 0));
                        target.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 50, 0));
                    }
                }
            }
            case FIRE -> {
                // Cozy campfire heal for allies + fire nova for enemies
                for (Player other : Bukkit.getOnlinePlayers()) {
                    if (other.getWorld().equals(player.getWorld()) && other.getLocation().distanceSquared(player.getLocation()) <= 64) {
                        if (other.equals(player) || data.trusted().contains(other.getUniqueId())) {
                            other.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 160, 1));
                            other.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, 240, 0));
                        }
                    }
                }
                for (Entity e : player.getNearbyEntities(7, 4, 7)) {
                    if (e instanceof LivingEntity target && isEnemy(player, data, target)) {
                        target.setFireTicks(140);
                        target.damage(6.5 * scale, player);
                    }
                }
                player.getWorld().spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, player.getLocation().add(0, 0.5, 0), 35, 1.5, 0.5, 1.5, 0.03);
            }
            case FLUX -> {
                int strikes = 0;
                for (Entity e : player.getNearbyEntities(9, 5, 9)) {
                    if (e instanceof LivingEntity target && isEnemy(player, data, target) && strikes < 4) {
                        target.getWorld().strikeLightningEffect(target.getLocation());
                        target.damage(7.5 * scale, player);
                        target.addPotionEffect(new PotionEffect(PotionEffectType.MINING_FATIGUE, 120, 1));
                        strikes++;
                    }
                }
            }
            case LIFE -> {
                // Circle of Life: buff trusted allies, drain/weaken enemies
                for (Player other : Bukkit.getOnlinePlayers()) {
                    if (other.getWorld().equals(player.getWorld()) && other.getLocation().distanceSquared(player.getLocation()) <= 64) {
                        if (other.equals(player) || data.trusted().contains(other.getUniqueId())) {
                            other.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 160, 2));
                            other.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, 240, 2));
                        } else {
                            other.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 120, 1));
                            other.damage(3.0 * scale, player);
                        }
                    }
                }
                player.getWorld().spawnParticle(Particle.HEART, player.getLocation().add(0, 1, 0), 35, 3, 0.5, 3, 0.05);
            }
            case PUFF -> {
                // Breezy Bash: launch enemies up then slam them down
                for (Entity e : player.getNearbyEntities(7, 4, 7)) {
                    if (e instanceof LivingEntity target && isEnemy(player, data, target)) {
                        target.setVelocity(new Vector(0, 1.4 * scale, 0));
                        Bukkit.getScheduler().runTaskLater(plugin, () -> {
                            if (target.isValid() && !target.isDead()) {
                                target.setVelocity(new Vector(0, -1.8, 0));
                                target.damage(5.5 * scale, player);
                            }
                        }, 16L);
                    }
                }
                player.playSound(player.getLocation(), Sound.ENTITY_BREEZE_WIND_BURST, 1f, 0.9f);
            }
            case SPEED -> {
                player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 180, 3));
                for (Entity e : player.getNearbyEntities(7, 4, 7)) {
                    if (e instanceof LivingEntity target && isEnemy(player, data, target)) {
                        target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 120, 3));
                        target.addPotionEffect(new PotionEffect(PotionEffectType.MINING_FATIGUE, 120, 2));
                    }
                }
            }
            case STRENGTH -> {
                player.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, 160, 2));
                for (Entity e : player.getNearbyEntities(6, 4, 6)) {
                    if (e instanceof LivingEntity target && isEnemy(player, data, target)) {
                        target.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 120, 1));
                        for (PotionEffect pe : new ArrayList<>(target.getActivePotionEffects())) {
                            if (pe.getType().equals(PotionEffectType.SPEED) || pe.getType().equals(PotionEffectType.REGENERATION)) {
                                target.removePotionEffect(pe.getType());
                            }
                        }
                    }
                }
            }
            case WEALTH -> {
                player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 160, 1));
                player.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, 240, 3));
                player.addPotionEffect(new PotionEffect(PotionEffectType.SATURATION, 100, 1));
            }
        }
        player.sendActionBar(Component.text(data.gemType().displayName() + " Tier 2 Activated!"));
    }

    private boolean isEnemy(Player caster, PlayerGemData data, LivingEntity target) {
        if (target.getUniqueId().equals(caster.getUniqueId())) return false;
        if (target instanceof Player tp) {
            return !data.trusted().contains(tp.getUniqueId());
        }
        return true;
    }
}
