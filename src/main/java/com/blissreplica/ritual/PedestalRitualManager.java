package com.blissreplica.ritual;

import com.blissreplica.BlissReplicaPlugin;
import com.blissreplica.data.PlayerGemData;
import com.blissreplica.item.CustomItemType;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

public class PedestalRitualManager {
    private final BlissReplicaPlugin plugin;
    private final Set<UUID> activeRituals = new HashSet<>();

    public PedestalRitualManager(BlissReplicaPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean isPedestalBlock(Block block) {
        if (block == null) return false;
        return block.getType() == Material.BEACON || block.getType() == Material.LODESTONE;
    }

    public boolean startRitual(Player player, Block pedestal, CustomItemType itemType) {
        if (activeRituals.contains(player.getUniqueId())) {
            player.sendMessage(Component.text("You already have an active ritual running."));
            return false;
        }

        PlayerGemData data = plugin.getOrCreate(player);
        if (itemType == CustomItemType.GEM_UPGRADER) {
            if (data.tier() >= 2) {
                player.sendMessage(Component.text("Your Gem is already Tier 2."));
                return false;
            }
            if (data.energy() < 5) {
                player.sendMessage(Component.text("Your Gem must be at least Pristine (5 Energy) to upgrade."));
                return false;
            }
        } else if (itemType == CustomItemType.RESTORATION_CORE) {
            if (!data.isBroken()) {
                player.sendMessage(Component.text("Restoration Core can only be used on a Broken (0 Energy) Gem."));
                return false;
            }
        } else {
            return false;
        }

        int duration = plugin.getConfig().getInt("ritual-duration-seconds", 20);
        activeRituals.add(player.getUniqueId());
        Location loc = pedestal.getLocation().add(0.5, 1.2, 0.5);

        if (plugin.getConfig().getBoolean("broadcast-rituals", true)) {
            Bukkit.broadcast(Component.text(
                "[Bliss Ritual] " + player.getName() + " started a " + itemType.displayName()
                + " ritual at X:" + pedestal.getX() + " Y:" + pedestal.getY() + " Z:" + pedestal.getZ() + "!"
            ));
        }

        new BukkitRunnable() {
            int remaining = duration;

            @Override
            public void run() {
                if (!player.isOnline() || player.isDead()) {
                    activeRituals.remove(player.getUniqueId());
                    cancel();
                    return;
                }
                if (remaining <= 0) {
                    activeRituals.remove(player.getUniqueId());
                    loc.getWorld().strikeLightningEffect(loc);
                    if (itemType == CustomItemType.GEM_UPGRADER) {
                        data.setTier(2);
                        player.sendMessage(Component.text("Ritual complete! Your " + data.gemType().displayName() + " Gem is now Tier 2!"));
                    } else {
                        data.setEnergy(5);
                        player.sendMessage(Component.text("Ritual complete! Your Gem has been restored to Pristine (5/10)!"));
                    }
                    plugin.syncGemInInventory(player, data);
                    cancel();
                    return;
                }
                loc.getWorld().spawnParticle(Particle.END_ROD, loc, 20, 0.5, 0.8, 0.5, 0.03);
                player.sendActionBar(Component.text("Ritual completing in " + remaining + "s..."));
                remaining--;
            }
        }.runTaskTimer(plugin, 0L, 20L);

        return true;
    }
}
