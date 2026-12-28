package pl.bosy.epet;

import org.bukkit.Color;

public enum Flavor {
    TRUSKAWKA("Truskawka", Color.fromRGB(255, 105, 180), '\uE001'),
    MIETA("Mięta", Color.fromRGB(110, 220, 255), '\uE002'),
    WINOGRONO("Winogrono", Color.fromRGB(150, 70, 220), '\uE003'),
    ARBUZ("Arbuz", Color.fromRGB(230, 50, 60), '\uE004'),
    CYTRYNA("Cytryna", Color.fromRGB(255, 225, 40), '\uE005'),
    JAGODA("Jagoda", Color.fromRGB(50, 70, 190), '\uE006');

    public final String label;
    public final Color color;
    public final char overlay;

    Flavor(String label, Color color, char overlay) {
        this.label = label;
        this.color = color;
        this.overlay = overlay;
    }

    public String id() { return name().toLowerCase(java.util.Locale.ROOT); }
}
