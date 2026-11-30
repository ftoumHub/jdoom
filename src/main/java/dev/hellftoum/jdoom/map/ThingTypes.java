package dev.hellftoum.jdoom.map;

import java.util.HashMap;
import java.util.Map;

/** Catalogue (partiel) des types d'objets de Doom 1, pour l'affichage et les paliers suivants. */
public final class ThingTypes {

    public enum Category { PLAYER, MONSTER, WEAPON, AMMO, HEALTH, ARMOR, KEY, POWERUP, DECOR }

    public record Info(String name, Category category, int radius) { }

    private static final Map<Integer, Info> TYPES = new HashMap<>();

    private static void put(int type, String name, Category c, int radius) {
        TYPES.put(type, new Info(name, c, radius));
    }

    static {
        put(1, "Joueur 1", Category.PLAYER, 16);
        for (int t = 2; t <= 4; t++) put(t, "Joueur " + t, Category.PLAYER, 16);
        put(11, "Départ deathmatch", Category.PLAYER, 16);

        put(3004, "Zombie", Category.MONSTER, 20);
        put(9, "Sergent", Category.MONSTER, 20);
        put(3001, "Imp", Category.MONSTER, 20);
        put(3002, "Démon", Category.MONSTER, 30);
        put(58, "Spectre", Category.MONSTER, 30);
        put(3006, "Âme perdue", Category.MONSTER, 16);
        put(3005, "Cacodémon", Category.MONSTER, 31);
        put(3003, "Baron de l'enfer", Category.MONSTER, 24);
        put(16, "Cyberdémon", Category.MONSTER, 40);
        put(7, "Spider Mastermind", Category.MONSTER, 128);

        put(2001, "Fusil à pompe", Category.WEAPON, 20);
        put(2002, "Mitrailleuse", Category.WEAPON, 20);
        put(2003, "Lance-roquettes", Category.WEAPON, 20);
        put(2004, "Fusil plasma", Category.WEAPON, 20);
        put(2005, "Tronçonneuse", Category.WEAPON, 20);
        put(2006, "BFG 9000", Category.WEAPON, 20);

        put(2007, "Chargeur", Category.AMMO, 20);
        put(2048, "Boîte de balles", Category.AMMO, 20);
        put(2008, "Cartouches", Category.AMMO, 20);
        put(2049, "Boîte de cartouches", Category.AMMO, 20);
        put(2010, "Roquette", Category.AMMO, 20);
        put(2046, "Caisse de roquettes", Category.AMMO, 20);
        put(2047, "Cellule", Category.AMMO, 20);
        put(17, "Pack de cellules", Category.AMMO, 20);
        put(8, "Sac à dos", Category.AMMO, 20);

        put(2011, "Stimpack", Category.HEALTH, 20);
        put(2012, "Medikit", Category.HEALTH, 20);
        put(2014, "Bonus santé", Category.HEALTH, 20);
        put(2013, "Sphère d'âme", Category.POWERUP, 20);

        put(2015, "Bonus armure", Category.ARMOR, 20);
        put(2018, "Armure verte", Category.ARMOR, 20);
        put(2019, "Armure bleue", Category.ARMOR, 20);

        put(5, "Carte bleue", Category.KEY, 20);
        put(6, "Carte jaune", Category.KEY, 20);
        put(13, "Carte rouge", Category.KEY, 20);
        put(40, "Crâne bleu", Category.KEY, 20);
        put(39, "Crâne jaune", Category.KEY, 20);
        put(38, "Crâne rouge", Category.KEY, 20);

        put(2022, "Invulnérabilité", Category.POWERUP, 20);
        put(2023, "Berserk", Category.POWERUP, 20);
        put(2024, "Invisibilité", Category.POWERUP, 20);
        put(2025, "Combinaison anti-radiations", Category.POWERUP, 20);
        put(2026, "Carte de l'ordinateur", Category.POWERUP, 20);
        put(2045, "Lunettes infrarouges", Category.POWERUP, 20);

        put(2035, "Baril", Category.DECOR, 10);
    }

    private ThingTypes() { }

    public static Info info(int type) {
        return TYPES.getOrDefault(type, new Info("Décor #" + type, Category.DECOR, 16));
    }

    /** Couleur de clé pour les cartes et crânes, sinon null. */
    public static String keyColor(int type) {
        return switch (type) {
            case 5, 40 -> "BLUE";
            case 6, 39 -> "YELLOW";
            case 13, 38 -> "RED";
            default -> null;
        };
    }
}
