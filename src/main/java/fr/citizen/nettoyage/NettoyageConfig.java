package fr.citizen.nettoyage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class NettoyageConfig {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Path FICHIER = Path.of("config", "citizennettoyage.json");

    public String fuseau = "Europe/Paris";

    // "HH:mm-HH:mm" ou "ferme". Si l'heure de fin est avant celle du début, on passe minuit.
    public Map<String, String> horaires = new LinkedHashMap<>();

    public int delaiApresFermetureMinutes = 2;
    public int intervalleNettoyageMinutes = 30;

    public Nettoyage nettoyage = new Nettoyage();
    public Protection protection = new Protection();
    public Sauvegarde sauvegarde = new Sauvegarde();
    public boolean liberationRam = true;
    public Discord discord = new Discord();

    public static class Nettoyage {
        public boolean items = true;
        public boolean fleches = true;
        public boolean orbesXp = true;
        public boolean monstres = true;
        // Seuls les monstres de ces mods sont retirés (évite de toucher aux dragons, PNJ, etc.)
        public List<String> monstresMods = new ArrayList<>(List.of("minecraft"));
        public List<String> monstresExclus = new ArrayList<>(List.of(
                "minecraft:wither",
                "minecraft:ender_dragon",
                "minecraft:elder_guardian",
                "minecraft:warden",
                "minecraft:shulker",
                "minecraft:piglin_brute"
        ));
    }

    public static class Protection {
        // Tout item dont l'ID commence par un de ces préfixes reste au sol (citizeneconomy:, citizenlames:, ...)
        public List<String> prefixesMods = new ArrayList<>(List.of("citizen"));
        public List<String> items = new ArrayList<>(List.of(
                "minecraft:elytra",
                "minecraft:nether_star",
                "minecraft:dragon_egg",
                "minecraft:totem_of_undying",
                "minecraft:beacon",
                "minecraft:netherite_ingot",
                "minecraft:netherite_block"
        ));
        public boolean itemsRenommes = true;
        public boolean itemsEnchantes = true;
        public boolean conteneursPleins = true;
    }

    public static class Sauvegarde {
        public boolean active = true;
        public int garder = 7;
        public String dossier = "backups/citizennettoyage";
    }

    public static class Discord {
        public String webhook = "";
        // false = rapport seulement pour le gros nettoyage de fermeture
        public boolean chaqueNettoyage = false;
    }

    private void remplirHorairesParDefaut() {
        if (!horaires.isEmpty()) return;
        horaires.put("LUNDI", "19:00-00:30");
        horaires.put("MARDI", "19:00-00:30");
        horaires.put("MERCREDI", "19:00-00:30");
        horaires.put("JEUDI", "19:00-00:30");
        horaires.put("VENDREDI", "19:00-00:30");
        horaires.put("SAMEDI", "18:00-03:00");
        horaires.put("DIMANCHE", "18:00-03:00");
    }

    public static NettoyageConfig charger() {
        NettoyageConfig config = null;
        if (Files.exists(FICHIER)) {
            try (Reader r = Files.newBufferedReader(FICHIER, StandardCharsets.UTF_8)) {
                config = GSON.fromJson(r, NettoyageConfig.class);
            } catch (Exception e) {
                CitizenNettoyage.LOGGER.error("Config citizennettoyage illisible, valeurs par défaut utilisées", e);
            }
        }
        if (config == null) config = new NettoyageConfig();
        if (config.horaires == null) config.horaires = new LinkedHashMap<>();
        if (config.nettoyage == null) config.nettoyage = new Nettoyage();
        if (config.protection == null) config.protection = new Protection();
        if (config.sauvegarde == null) config.sauvegarde = new Sauvegarde();
        if (config.discord == null) config.discord = new Discord();
        config.remplirHorairesParDefaut();
        config.sauver();
        return config;
    }

    public void sauver() {
        try {
            Files.createDirectories(FICHIER.getParent());
            try (Writer w = Files.newBufferedWriter(FICHIER, StandardCharsets.UTF_8)) {
                GSON.toJson(this, w);
            }
        } catch (IOException e) {
            CitizenNettoyage.LOGGER.error("Impossible d'écrire config/citizennettoyage.json", e);
        }
    }
}
