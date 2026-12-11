package com.blissreplica.data;

import com.blissreplica.gem.GemType;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class PlayerGemData {
    private final UUID uuid;
    private GemType gemType;
    private int tier;
    private int energy;
    private final Set<UUID> trusted = new HashSet<>();

    public PlayerGemData(UUID uuid, GemType gemType, int tier, int energy) {
        this.uuid = uuid;
        this.gemType = gemType;
        this.tier = Math.max(1, Math.min(2, tier));
        this.energy = Math.max(0, Math.min(10, energy));
    }

    public UUID uuid() { return uuid; }
    public GemType gemType() { return gemType; }
    public void setGemType(GemType gemType) { this.gemType = gemType; }
    public int tier() { return tier; }
    public void setTier(int tier) { this.tier = Math.max(1, Math.min(2, tier)); }
    public int energy() { return energy; }

    public void setEnergy(int energy) {
        this.energy = Math.max(0, Math.min(10, energy));
        if (this.energy == 0) {
            this.tier = 1;
        }
    }

    public Set<UUID> trusted() { return trusted; }
    public boolean isBroken() { return energy == 0; }
    public boolean canUsePassives() { return energy >= 2; }
    public boolean canUseAbilities() { return energy >= 2; }
}
