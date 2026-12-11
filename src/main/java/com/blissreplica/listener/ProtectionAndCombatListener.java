package com.blissreplica.listener;

import com.blissreplica.BlissReplicaPlugin;
import com.blissreplica.data.PlayerGemData;
import com.blissreplica.gem.GemType;
import com.blissreplica.item.CustomItemType;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

public class ProtectionAndCombatListener implements Listener {
    private final BlissReplicaPlugin plugin;

    public ProtectionAndCombatListener(BlissReplicaPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        PlayerGemData data = plugin.getOrCreate(player);
        plugin.ensurePlayerHasGem(player, data);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        PlayerGemData victimData = plugin.getOrCreate(victim);
        int loss = plugin.getConfig().getInt("energy-loss-on-death", 1);
        victimData.setEnergy(victimData.energy() - loss);
        plugin.syncGemInInventory(victim, victimData);

        Player killer = victim.getKiller();
        if (killer != null && !killer.getUniqueId().equals(victim.getUniqueId())) {
            PlayerGemData killerData = plugin.getOrCreate(killer);
            if (killerData.energy() >= 10 && plugin.getConfig().getBoolean("drop-energy-bottle-at-max", true)) {
                victim.getWorld().dropItemNaturally(victim.getLocation(), plugin.createCustomItem(CustomItemType.ENERGY_BOTTLE));
            } else {
                int gain = plugin.getConfig().getInt("energy-gain-on-kill", 1);
                killerData.setEnergy(killerData.energy() + gain);
                plugin.syncGemInInventory(killer, killerData);
            }
            // Astra soul capture heal on kill
            if (killerData.gemType() == GemType.ASTRA && killerData.canUsePassives()) {
                AttributeInstance hp = killer.getAttribute(Attribute.MAX_HEALTH);
                double max = hp != null ? hp.getValue() : 20.0;
                killer.setHealth(Math.min(max, killer.getHealth() + 4.0));
            }
        }
    }

    @EventHandler
    public void onEntityDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        PlayerGemData data = plugin.getOrCreate(player);
        if (data.gemType() == GemType.PUFF && data.canUsePassives()
                && (event.getCause() == EntityDamageEvent.DamageCause.FALL || event.getCause() == EntityDamageEvent.DamageCause.FLY_INTO_WALL)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onEntityDamageByEntity(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player attacker)) return;
        PlayerGemData data = plugin.getOrCreate(attacker);
        if (!data.canUsePassives()) return;

        // Strength bonus damage on critical / sprint hits
        if (data.gemType() == GemType.STRENGTH && (attacker.isSprinting() || attacker.getFallDistance() > 0f)) {
            event.setDamage(event.getDamage() * 1.15);
        }

        // Life drain on hit
        if (data.gemType() == GemType.LIFE && event.getEntity() instanceof LivingEntity) {
            AttributeInstance hp = attacker.getAttribute(Attribute.MAX_HEALTH);
            double max = hp != null ? hp.getValue() : 20.0;
            attacker.setHealth(Math.min(max, attacker.getHealth() + 0.75));
        }

        // Flux extra armor durability shred on player hit
        if (data.gemType() == GemType.FLUX && event.getEntity() instanceof Player victim) {
            for (ItemStack armor : victim.getInventory().getArmorContents()) {
                if (armor != null && armor.getType() != Material.AIR && armor.getItemMeta() instanceof org.bukkit.inventory.meta.Damageable dmg) {
                    dmg.setDamage(Math.min(armor.getType().getMaxDurability(), dmg.getDamage() + 3));
                    armor.setItemMeta(dmg);
                }
            }
        }
    }

    @EventHandler
    public void onBlockBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        PlayerGemData data = plugin.getOrCreate(player);
        if (!data.canUsePassives()) return;

        // Fire auto-smelt
        if (data.gemType() == GemType.FIRE) {
            Block b = event.getBlock();
            Material smelted = switch (b.getType()) {
                case RAW_IRON_BLOCK, IRON_ORE, DEEPSLATE_IRON_ORE -> Material.IRON_INGOT;
                case RAW_GOLD_BLOCK, GOLD_ORE, DEEPSLATE_GOLD_ORE, NETHER_GOLD_ORE -> Material.GOLD_INGOT;
                case RAW_COPPER_BLOCK, COPPER_ORE, DEEPSLATE_COPPER_ORE -> Material.COPPER_INGOT;
                default -> null;
            };
            if (smelted != null) {
                event.setDropItems(false);
                b.getWorld().dropItemNaturally(b.getLocation().add(0.5, 0.5, 0.5), new ItemStack(smelted));
            }
        }
    }

    // Tier 1: Gem in Offhand + Crouch + F
    @EventHandler
    public void onSwapHand(PlayerSwapHandItemsEvent event) {
        Player player = event.getPlayer();
        ItemStack fromOffhand = event.getMainHandItem();
        if (!plugin.isBlissGem(fromOffhand)) return;
        if (!player.isSneaking()) return;

        event.setCancelled(true);
        PlayerGemData data = plugin.getOrCreate(player);
        plugin.abilityManager().trigger(player, data, false);
    }

    // Tier 2: Gem in Main Hand + Left-Click or Right-Click
    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;

        Action action = event.getAction();
        boolean isLeft = (action == Action.LEFT_CLICK_AIR || action == Action.LEFT_CLICK_BLOCK);
        boolean isRight = (action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK);
        if (!isLeft && !isRight) return;

        Player player = event.getPlayer();
        ItemStack item = event.getItem();
        if (item == null) return;

        if (plugin.isBlissGem(item)) {
            event.setCancelled(true);
            PlayerGemData data = plugin.getOrCreate(player);
            if (data.tier() < 2) {
                player.sendActionBar(Component.text("Tier 2 required for Main-Hand abilities! Put in Offhand + Crouch + F for Tier 1."));
                return;
            }
            plugin.abilityManager().trigger(player, data, true);
            return;
        }

        if (!isRight) return;
        CustomItemType custom = plugin.getCustomItemType(item);
        if (custom == null) return;
        event.setCancelled(true);

        if ((custom == CustomItemType.GEM_UPGRADER || custom == CustomItemType.RESTORATION_CORE)
                && event.getClickedBlock() != null
                && plugin.ritualManager().isPedestalBlock(event.getClickedBlock())) {
            if (plugin.ritualManager().startRitual(player, event.getClickedBlock(), custom)) {
                item.setAmount(item.getAmount() - 1);
            }
            return;
        }

        PlayerGemData data = plugin.getOrCreate(player);
        switch (custom) {
            case ENERGY_BOTTLE -> {
                if (data.energy() >= 10) {
                    player.sendMessage(Component.text("Your Gem is already at Pristine +5 (10/10)."));
                    return;
                }
                data.setEnergy(data.energy() + 1);
                item.setAmount(item.getAmount() - 1);
                plugin.syncGemInInventory(player, data);
                player.sendMessage(Component.text("Consumed Energy Bottle! Energy: " + data.energy() + "/10."));
            }
            case REPAIR_KIT -> {
                if (data.isBroken() || data.energy() >= 5) {
                    player.sendMessage(Component.text("Repair Kits only work between 1 and 4 Energy."));
                    return;
                }
                data.setEnergy(Math.min(5, data.energy() + 2));
                item.setAmount(item.getAmount() - 1);
                plugin.syncGemInInventory(player, data);
                player.sendMessage(Component.text("Repaired Gem! Energy: " + data.energy() + "/10."));
            }
            case GEM_TRADER -> {
                GemType[] all = GemType.values();
                GemType next = data.gemType();
                while (next == data.gemType()) {
                    next = all[ThreadLocalRandom.current().nextInt(all.length)];
                }
                data.setGemType(next);
                item.setAmount(item.getAmount() - 1);
                plugin.syncGemInInventory(player, data);
                player.sendMessage(Component.text("Traded Gem! You now wield the " + next.displayName() + " Gem."));
            }
            default -> player.sendMessage(Component.text("Right-click a Beacon or Lodestone Pedestal with this item to start a ritual."));
        }
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent event) {
        if (plugin.getConfig().getBoolean("block-gem-drop", true) && plugin.isBlissGem(event.getItemDrop().getItemStack())) {
            event.setCancelled(true);
            event.getPlayer().sendActionBar(Component.text("You cannot drop your Bliss Gem."));
        }
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!plugin.getConfig().getBoolean("block-gem-containers", true)) return;
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (!plugin.isBlissGem(event.getCurrentItem()) && !plugin.isBlissGem(event.getCursor())) return;

        if (event.getView().getTopInventory() != event.getView().getBottomInventory()
                && event.getClickedInventory() == event.getView().getTopInventory()) {
            event.setCancelled(true);
            player.sendActionBar(Component.text("Bliss Gems cannot be stored in containers."));
        }
    }

    @EventHandler
    public void onEntityInteract(PlayerInteractEntityEvent event) {
        if (!plugin.getConfig().getBoolean("block-gem-item-frames", true)) return;
        if (event.getRightClicked() instanceof ItemFrame) {
            ItemStack main = event.getPlayer().getInventory().getItemInMainHand();
            ItemStack off = event.getPlayer().getInventory().getItemInOffHand();
            if (plugin.isBlissGem(main) || plugin.isBlissGem(off)) {
                event.setCancelled(true);
            }
        }
    }
}
