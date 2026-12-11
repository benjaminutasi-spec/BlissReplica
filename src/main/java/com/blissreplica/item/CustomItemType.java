package com.blissreplica.item;

import org.bukkit.Material;

public enum CustomItemType {
    ENERGY_BOTTLE("Energy Bottle", Material.EXPERIENCE_BOTTLE, 2001, "Right-click to restore +1 Gem Energy"),
    GEM_UPGRADER("Gem Upgrader", Material.NETHER_STAR, 2002, "Use at a Pedestal at 5+ Energy to reach Tier 2"),
    GEM_TRADER("Gem Trader", Material.ECHO_SHARD, 2003, "Right-click to reroll your Gem type while keeping Energy"),
    REPAIR_KIT("Repair Kit", Material.AMETHYST_CLUSTER, 2004, "Right-click to restore +2 Energy on a damaged Gem"),
    RESTORATION_CORE("Restoration Core", Material.HEART_OF_THE_SEA, 2005, "Restores a Broken (0 Energy) Gem at a Pedestal to Pristine (5)");

    private final String displayName;
    private final Material material;
    private final int customModelData;
    private final String description;

    CustomItemType(String displayName, Material material, int customModelData, String description) {
        this.displayName = displayName;
        this.material = material;
        this.customModelData = customModelData;
        this.description = description;
    }

    public String displayName() { return displayName; }
    public Material material() { return material; }
    public int customModelData() { return customModelData; }
    public String description() { return description; }

    public static CustomItemType fromString(String raw) {
        if (raw == null) return null;
        for (CustomItemType t : values()) {
            if (t.name().equalsIgnoreCase(raw) || t.displayName.replace(" ", "").equalsIgnoreCase(raw.replace(" ", ""))) {
                return t;
            }
        }
        return null;
    }
}
