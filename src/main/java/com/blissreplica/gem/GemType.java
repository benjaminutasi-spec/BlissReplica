package com.blissreplica.gem;

public enum GemType {
    ASTRA("Astra", 1001),
    FIRE("Fire", 1002),
    FLUX("Flux", 1003),
    LIFE("Life", 1004),
    PUFF("Puff", 1005),
    SPEED("Speed", 1006),
    STRENGTH("Strength", 1007),
    WEALTH("Wealth", 1008);

    private final String displayName;
    private final int customModelData;

    GemType(String displayName, int customModelData) {
        this.displayName = displayName;
        this.customModelData = customModelData;
    }

    public String displayName() { return displayName; }
    public int customModelData() { return customModelData; }

    public static String energyStage(int energy) {
        int e = Math.max(0, Math.min(10, energy));
        return switch (e) {
            case 0 -> "Broken";
            case 1 -> "Ruined";
            case 2 -> "Damaged";
            case 3 -> "Cracked";
            case 4 -> "Scratched";
            case 5 -> "Pristine";
            case 6 -> "Pristine +1";
            case 7 -> "Pristine +2";
            case 8 -> "Pristine +3";
            case 9 -> "Pristine +4";
            default -> "Pristine +5";
        };
    }

    public static GemType fromString(String raw) {
        if (raw == null) return null;
        for (GemType type : values()) {
            if (type.name().equalsIgnoreCase(raw) || type.displayName.equalsIgnoreCase(raw)) {
                return type;
            }
        }
        return null;
    }
}
