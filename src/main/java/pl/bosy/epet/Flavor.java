package pl.bosy.epet;

import org.bukkit.Color;

public enum Flavor {
    TRUSKAWKA("Truskawka", Color.fromRGB(255, 105, 180), '\uE001', "Onieśmielasz graczy w 6 kratkach:", "stoją w miejscu przez 2,5 s"),
    MIETA("Mięta", Color.fromRGB(110, 220, 255), '\uE002', "Mrozisz graczy w 6 kratkach:", "chodzą wolniej przez 5 s"),
    WINOGRONO("Winogrono", Color.fromRGB(150, 70, 220), '\uE003', "Graczom w 6 kratkach", "miesza przedmioty na pasku"),
    ARBUZ("Arbuz", Color.fromRGB(230, 50, 60), '\uE004', "Podbijasz graczy: pajęczyna, ciemność,", "wolne chodzenie 5 s, brak niszczenia 3 s"),
    CYTRYNA("Cytryna", Color.fromRGB(255, 225, 40), '\uE005', "Szybkość II na 15 s", "Siła II na 10 s"),
    JAGODA("Jagoda", Color.fromRGB(50, 70, 190), '\uE006', "Znikasz razem ze zbroją na 3 s,", "a Twoja kopia ucieka w losową stronę"),
    SAKURA("Sakura (legendarny)", Color.fromRGB(255, 183, 213), '\uE001', "Płatki wiśni wokół Ciebie,", "Regeneracja II przez 6 s");

    public final String label;
    public final Color color;
    public final char overlay;
    public final String line1;
    public final String line2;

    Flavor(String label, Color color, char overlay, String line1, String line2) {
        this.line1 = line1;
        this.line2 = line2;
        this.label = label;
        this.color = color;
        this.overlay = overlay;
    }

    public String id() { return name().toLowerCase(java.util.Locale.ROOT); }
}
