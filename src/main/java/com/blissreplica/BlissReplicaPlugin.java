package com.blissreplica;
import com.blissreplica.ability.GemAbilityManager;
import com.blissreplica.data.PlayerGemData;
import com.blissreplica.gem.GemType;
import com.blissreplica.item.CustomItemType;
import com.blissreplica.listener.ProtectionAndCombatListener;
import com.blissreplica.ritual.PedestalRitualManager;
import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

public class BlissReplicaPlugin extends JavaPlugin {
    private final Map<UUID, PlayerGemData> players = new HashMap<>();
    private final Map<UUID, Inventory> wealthBags = new HashMap<>();
    private NamespacedKey gemKey;
    private NamespacedKey customItemKey;
    private GemAbilityManager abilityManager;
    private PedestalRitualManager ritualManager;
    private File dataFile;
    private FileConfiguration dataConfig;
    private int sharedEnergyPool;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.gemKey = new NamespacedKey(this, "bliss_gem_type");
        this.customItemKey = new NamespacedKey(this, "bliss_custom_item");
        this.sharedEnergyPool = getConfig().getInt("initial-shared-pool", 0);
        setupDataFile();
        loadPlayers();
        this.abilityManager = new GemAbilityManager(this);
        this.ritualManager = new PedestalRitualManager(this);

        if (getConfig().getBoolean("enable-custom-recipes", true)) {
            registerRecipes();
        }

        Bukkit.getPluginManager().registerEvents(new ProtectionAndCombatListener(this), this);
        Objects.requireNonNull(getCommand("bliss")).setExecutor(this);
        Objects.requireNonNull(getCommand("trust")).setExecutor(this);
        Objects.requireNonNull(getCommand("untrust")).setExecutor(this);
    }

    @Override
    public void onDisable() {
        savePlayers();
    }

    public GemAbilityManager abilityManager() { return abilityManager; }
    public PedestalRitualManager ritualManager() { return ritualManager; }

    private void registerRecipes() {
        ShapedRecipe upgrader = new ShapedRecipe(new NamespacedKey(this, "recipe_upgrader"), createCustomItem(CustomItemType.GEM_UPGRADER));
        upgrader.shape("DND", "NSN", "DND");
        upgrader.setIngredient('D', Material.DIAMOND_BLOCK);
        upgrader.setIngredient('N', Material.NETHERITE_INGOT);
        upgrader.setIngredient('S', Material.NETHER_STAR);
        Bukkit.addRecipe(upgrader);

        ShapedRecipe trader = new ShapedRecipe(new NamespacedKey(this, "recipe_trader"), createCustomItem(CustomItemType.GEM_TRADER));
        trader.shape("GEG", "EAE", "GEG");
        trader.setIngredient('G', Material.GOLD_BLOCK);
        trader.setIngredient('E', Material.EMERALD_BLOCK);
        trader.setIngredient('A', Material.AMETHYST_SHARD);
        Bukkit.addRecipe(trader);

        ShapedRecipe repair = new ShapedRecipe(new NamespacedKey(this, "recipe_repair"), createCustomItem(CustomItemType.REPAIR_KIT));
        repair.shape("IAI", "ADA", "IAI");
        repair.setIngredient('I', Material.IRON_BLOCK);
        repair.setIngredient('A', Material.AMETHYST_BLOCK);
        repair.setIngredient('D', Material.DIAMOND);
        Bukkit.addRecipe(repair);

        ShapedRecipe restore = new ShapedRecipe(new NamespacedKey(this, "recipe_restore"), createCustomItem(CustomItemType.RESTORATION_CORE));
        restore.shape("TBT", "BHB", "TBT");
        restore.setIngredient('T', Material.TOTEM_OF_UNDYING);
        restore.setIngredient('B', Material.BEACON);
        restore.setIngredient('H', Material.HEART_OF_THE_SEA);
        Bukkit.addRecipe(restore);
    }

    private void setupDataFile() {
        this.dataFile = new File(getDataFolder(), "players.yml");
        if (!dataFile.exists()) {
            dataFile.getParentFile().mkdirs();
            try {
                dataFile.createNewFile();
            } catch (IOException e) {
                getLogger().severe("Failed to create players.yml: " + e.getMessage());
            }
        }
        this.dataConfig = YamlConfiguration.loadConfiguration(dataFile);
    }

    private void loadPlayers() {
        this.sharedEnergyPool = dataConfig.getInt("shared-pool", getConfig().getInt("initial-shared-pool", 0));
        if (!dataConfig.isConfigurationSection("players")) return;
        for (String rawId : dataConfig.getConfigurationSection("players").getKeys(false)) {
            UUID uuid = UUID.fromString(rawId);
            String path = "players." + rawId + ".";
            GemType type = GemType.fromString(dataConfig.getString(path + "gem", "STRENGTH"));
            if (type == null) type = GemType.STRENGTH;
            int tier = dataConfig.getInt(path + "tier", 1);
            int energy = dataConfig.getInt(path + "energy", getConfig().getInt("default-energy", 5));
            PlayerGemData data = new PlayerGemData(uuid, type, tier, energy);
            for (String trustedId : dataConfig.getStringList(path + "trusted")) {
                data.trusted().add(UUID.fromString(trustedId));
            }
            players.put(uuid, data);
        }
    }

    public void savePlayers() {
        dataConfig.set("shared-pool", sharedEnergyPool);
        for (Map.Entry<UUID, PlayerGemData> entry : players.entrySet()) {
            String path = "players." + entry.getKey() + ".";
            PlayerGemData d = entry.getValue();
            dataConfig.set(path + "gem", d.gemType().name());
            dataConfig.set(path + "tier", d.tier());
            dataConfig.set(path + "energy", d.energy());
            dataConfig.set(path + "trusted", d.trusted().stream().map(UUID::toString).toList());
        }
        try {
            dataConfig.save(dataFile);
        } catch (IOException e) {
            getLogger().severe("Failed to save players.yml: " + e.getMessage());
        }
    }

    public PlayerGemData getOrCreate(Player player) {
        return players.computeIfAbsent(player.getUniqueId(), id -> {
            GemType[] values = GemType.values();
            GemType randomGem = values[ThreadLocalRandom.current().nextInt(values.length)];
            int startEnergy = getConfig().getInt("default-energy", 5);
            return new PlayerGemData(id, randomGem, 1, startEnergy);
        });
    }

    public boolean isBlissGem(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer().has(gemKey, PersistentDataType.STRING);
    }

    public CustomItemType getCustomItemType(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        String raw = item.getItemMeta().getPersistentDataContainer().get(customItemKey, PersistentDataType.STRING);
        return CustomItemType.fromString(raw);
    }

    public ItemStack createCustomItem(CustomItemType type) {
        ItemStack stack = new ItemStack(type.material());
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.text(type.displayName()));
            meta.lore(List.of(Component.text(type.description())));
            meta.setCustomModelData(type.customModelData());
            meta.setEnchantmentGlintOverride(true);
            meta.getPersistentDataContainer().set(customItemKey, PersistentDataType.STRING, type.name());
            stack.setItemMeta(meta);
        }
        return stack;
    }

    public ItemStack createGemItem(PlayerGemData data) {
        String matName = getConfig().getString("gem-material", "AMETHYST_SHARD");
        Material mat = Material.matchMaterial(matName);
        if (mat == null) mat = Material.AMETHYST_SHARD;

        ItemStack stack = new ItemStack(mat);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            String stage = GemType.energyStage(data.energy());
            meta.displayName(Component.text(data.gemType().displayName() + " Gem (Tier " + data.tier() + ")"));
            meta.lore(List.of(
                Component.text("Energy: " + data.energy() + "/10 (" + stage + ")"),
                Component.text("Offhand + Crouch + F: Tier 1 | Main Hand L/R-Click: Tier 2")
            ));
            meta.setCustomModelData(data.gemType().customModelData() + (data.tier() == 2 ? 100 : 0));
            meta.getPersistentDataContainer().set(gemKey, PersistentDataType.STRING, data.gemType().name());
            if (data.energy() >= 10) {
                meta.setEnchantmentGlintOverride(true);
            } else if (data.tier() == 2) {
                meta.addEnchant(Enchantment.UNBREAKING, 1, true);
            }
            stack.setItemMeta(meta);
        }
        return stack;
    }

    public void ensurePlayerHasGem(Player player, PlayerGemData data) {
        boolean found = false;
        for (int i = 0; i < player.getInventory().getSize(); i++) {
            ItemStack item = player.getInventory().getItem(i);
            if (isBlissGem(item)) {
                if (!found) {
                    player.getInventory().setItem(i, createGemItem(data));
                    found = true;
                } else {
                    player.getInventory().setItem(i, null);
                }
            }
        }
        if (!found) {
            player.getInventory().addItem(createGemItem(data));
        }
    }

    public void syncGemInInventory(Player player, PlayerGemData data) {
        ensurePlayerHasGem(player, data);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String cmdName = command.getName().toLowerCase();
        if (cmdName.equals("trust") || cmdName.equals("untrust")) {
            if (!(sender instanceof Player p) || args.length < 1) return false;
            return handleTrust(p, args[0], cmdName.equals("trust"));
        }

        if (args.length == 0 || args[0].equalsIgnoreCase("info")) {
            if (!(sender instanceof Player p)) return true;
            PlayerGemData d = getOrCreate(p);
            p.sendMessage(Component.text(
                "Gem: " + d.gemType().displayName()
                + " | Tier: " + d.tier()
                + " | Energy: " + d.energy() + "/10 (" + GemType.energyStage(d.energy()) + ")"
            ));
            return true;
        }

        if (args[0].equalsIgnoreCase("bag") && sender instanceof Player p) {
            PlayerGemData d = getOrCreate(p);
            if (d.gemType() != GemType.WEALTH || !d.canUsePassives()) {
                p.sendMessage(Component.text("Wealth Gem (active) is required for /bliss bag."));
                return true;
            }
            Inventory bag = wealthBags.computeIfAbsent(p.getUniqueId(), k -> Bukkit.createInventory(p, 27, Component.text("Wealth Bag")));
            p.openInventory(bag);
            return true;
        }

        if (args[0].equalsIgnoreCase("pool")) {
            if (args.length == 1) {
                sender.sendMessage(Component.text("Shared Energy Pool: " + sharedEnergyPool));
                return true;
            }
            if (sender instanceof Player p) {
                PlayerGemData d = getOrCreate(p);
                if (args[1].equalsIgnoreCase("deposit") && d.energy() > 1) {
                    d.setEnergy(d.energy() - 1);
                    sharedEnergyPool++;
                    syncGemInInventory(p, d);
                    p.sendMessage(Component.text("Deposited 1 Energy into Shared Pool (Total: " + sharedEnergyPool + ")."));
                    return true;
                }
                if (args[1].equalsIgnoreCase("withdraw") && sharedEnergyPool > 0 && d.energy() < 10) {
                    sharedEnergyPool--;
                    d.setEnergy(d.energy() + 1);
                    syncGemInInventory(p, d);
                    p.sendMessage(Component.text("Withdrew 1 Energy from Shared Pool (Remaining: " + sharedEnergyPool + ")."));
                    return true;
                }
            }
        }

        if (args[0].equalsIgnoreCase("trust") && args.length >= 2 && sender instanceof Player p) {
            return handleTrust(p, args[1], true);
        }
        if (args[0].equalsIgnoreCase("untrust") && args.length >= 2 && sender instanceof Player p) {
            return handleTrust(p, args[1], false);
        }

        if (!sender.hasPermission("blissreplica.admin")) {
            sender.sendMessage(Component.text("You do not have permission for admin Bliss commands."));
            return true;
        }

        if (args[0].equalsIgnoreCase("givegem") && sender instanceof Player p) {
            PlayerGemData d = getOrCreate(p);
            if (args.length >= 2) {
                GemType parsed = GemType.fromString(args[1]);
                if (parsed == null) {
                    p.sendMessage(Component.text("Valid gems: Astra, Fire, Flux, Life, Puff, Speed, Strength, Wealth"));
                    return true;
                }
                d.setGemType(parsed);
            }
            syncGemInInventory(p, d);
            p.sendMessage(Component.text("Equipped " + d.gemType().displayName() + " Gem."));
            return true;
        }

        if (args[0].equalsIgnoreCase("giveitem") && args.length >= 2 && sender instanceof Player p) {
            CustomItemType itemType = CustomItemType.fromString(args[1]);
            if (itemType == null) {
                p.sendMessage(Component.text("Valid items: ENERGY_BOTTLE, GEM_UPGRADER, GEM_TRADER, REPAIR_KIT, RESTORATION_CORE"));
                return true;
            }
            p.getInventory().addItem(createCustomItem(itemType));
            p.sendMessage(Component.text("Received " + itemType.displayName() + "."));
            return true;
        }

        if (args[0].equalsIgnoreCase("setgem") && args.length >= 3) {
            Player target = Bukkit.getPlayerExact(args[1]);
            GemType type = GemType.fromString(args[2]);
            if (target != null && type != null) {
                PlayerGemData d = getOrCreate(target);
                d.setGemType(type);
                syncGemInInventory(target, d);
                sender.sendMessage(Component.text("Set " + target.getName() + "'s gem to " + type.displayName() + "."));
            }
            return true;
        }

        if (args[0].equalsIgnoreCase("setenergy") && args.length >= 3) {
            Player target = Bukkit.getPlayerExact(args[1]);
            if (target != null) {
                try {
                    int val = Integer.parseInt(args[2]);
                    PlayerGemData d = getOrCreate(target);
                    d.setEnergy(val);
                    syncGemInInventory(target, d);
                    sender.sendMessage(Component.text("Set " + target.getName() + "'s energy to " + d.energy() + "/10."));
                } catch (NumberFormatException ignored) {}
            }
            return true;
        }

        if (args[0].equalsIgnoreCase("settier") && args.length >= 3) {
            Player target = Bukkit.getPlayerExact(args[1]);
            if (target != null) {
                try {
                    int tier = Integer.parseInt(args[2]);
                    PlayerGemData d = getOrCreate(target);
                    d.setTier(tier);
                    syncGemInInventory(target, d);
                    sender.sendMessage(Component.text("Set " + target.getName() + "'s tier to " + d.tier() + "."));
                } catch (NumberFormatException ignored) {}
            }
            return true;
        }

        if (args[0].equalsIgnoreCase("reload")) {
            reloadConfig();
            sender.sendMessage(Component.text("BlissReplica configuration reloaded."));
            return true;
        }

        return false;
    }

    private boolean handleTrust(Player player, String targetName, boolean add) {
        Player target = Bukkit.getPlayerExact(targetName);
        if (target == null) {
            player.sendMessage(Component.text("Player must be online."));
            return true;
        }
        PlayerGemData d = getOrCreate(player);
        if (add) {
            d.trusted().add(target.getUniqueId());
            player.sendMessage(Component.text("Trusted " + target.getName() + "."));
        } else {
            d.trusted().remove(target.getUniqueId());
            player.sendMessage(Component.text("Untrusted " + target.getName() + "."));
        }
        return true;
    }
}
