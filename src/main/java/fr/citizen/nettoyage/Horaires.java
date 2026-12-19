package fr.citizen.nettoyage;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Locale;
import java.util.Map;

public final class Horaires {

    public static final String[] JOURS = {"LUNDI", "MARDI", "MERCREDI", "JEUDI", "VENDREDI", "SAMEDI", "DIMANCHE"};

    private Horaires() {}

    public static String nomJour(DayOfWeek jour) {
        return JOURS[jour.getValue() - 1];
    }

    public static DayOfWeek jourDepuisNom(String nom) {
        String n = nom.toUpperCase(Locale.ROOT);
        for (int i = 0; i < JOURS.length; i++) {
            if (JOURS[i].equals(n)) return DayOfWeek.of(i + 1);
        }
        return null;
    }

    /** Vérifie qu'une plage est valide : "19:00-00:30" ou "ferme". */
    public static boolean plageValide(String plage) {
        if (plage == null) return false;
        if (plage.equalsIgnoreCase("ferme")) return true;
        return lirePlage(plage) != null;
    }

    private static LocalTime[] lirePlage(String plage) {
        String[] morceaux = plage.trim().split("-");
        if (morceaux.length != 2) return null;
        try {
            return new LocalTime[]{LocalTime.parse(morceaux[0].trim()), LocalTime.parse(morceaux[1].trim())};
        } catch (Exception e) {
            return null;
        }
    }

    public static ZoneId zone(NettoyageConfig config) {
        try {
            return ZoneId.of(config.fuseau);
        } catch (Exception e) {
            return ZoneId.of("Europe/Paris");
        }
    }

    public static ZonedDateTime maintenant(NettoyageConfig config) {
        return ZonedDateTime.now(zone(config));
    }

    public static boolean estOuvert(NettoyageConfig config, ZonedDateTime maintenant) {
        LocalDateTime m = maintenant.toLocalDateTime();
        LocalDate aujourdhui = m.toLocalDate();
        // On regarde la plage du jour et celle de la veille (qui peut déborder après minuit)
        return dansPlage(config.horaires, aujourdhui, m) || dansPlage(config.horaires, aujourdhui.minusDays(1), m);
    }

    private static boolean dansPlage(Map<String, String> horaires, LocalDate jour, LocalDateTime m) {
        String plage = horaires.get(nomJour(jour.getDayOfWeek()));
        if (plage == null || plage.equalsIgnoreCase("ferme")) return false;
        LocalTime[] t = lirePlage(plage);
        if (t == null) return false;
        LocalDateTime debut = jour.atTime(t[0]);
        LocalDateTime fin = jour.atTime(t[1]);
        if (!fin.isAfter(debut)) fin = fin.plusDays(1);
        return !m.isBefore(debut) && m.isBefore(fin);
    }

    /** Prochaine ouverture (recherche sur 8 jours), ou null si le serveur est fermé toute la semaine. */
    public static LocalDateTime prochaineOuverture(NettoyageConfig config, ZonedDateTime maintenant) {
        LocalDateTime m = maintenant.toLocalDateTime();
        for (int i = 0; i <= 7; i++) {
            LocalDate jour = m.toLocalDate().plusDays(i);
            String plage = config.horaires.get(nomJour(jour.getDayOfWeek()));
            if (plage == null || plage.equalsIgnoreCase("ferme")) continue;
            LocalTime[] t = lirePlage(plage);
            if (t == null) continue;
            LocalDateTime debut = jour.atTime(t[0]);
            if (debut.isAfter(m)) return debut;
        }
        return null;
    }
}
