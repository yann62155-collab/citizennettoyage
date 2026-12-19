package fr.citizen.nettoyage;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public final class Commandes {

    private static final DateTimeFormatter AFFICHAGE = DateTimeFormatter.ofPattern("EEEE dd/MM 'à' HH'h'mm", Locale.FRENCH);

    private Commandes() {}

    public static void enregistrer(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("cnettoyage")
                .requires(s -> s.hasPermission(2))
                .executes(Commandes::aide)
                .then(Commands.literal("statut").executes(Commandes::statut))
                .then(Commands.literal("lancer")
                        .executes(c -> lancer(c, false))
                        .then(Commands.literal("complet").executes(c -> lancer(c, true))))
                .then(Commands.literal("items").executes(Commandes::itemsSeulement))
                .then(Commands.literal("horaires")
                        .executes(Commandes::afficherHoraires)
                        .then(Commands.argument("jour", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(Horaires.JOURS, b))
                                .then(Commands.argument("plage", StringArgumentType.greedyString())
                                        .suggests((c, b) -> SharedSuggestionProvider.suggest(new String[]{"19:00-00:30", "18:00-03:00", "ferme"}, b))
                                        .executes(Commandes::changerHoraire))))
                .then(Commands.literal("proteger")
                        .then(Commands.literal("main").executes(Commandes::protegerMain))
                        .then(Commands.literal("liste").executes(Commandes::listeProtection))
                        .then(Commands.literal("ajouter")
                                .then(Commands.argument("item", StringArgumentType.greedyString())
                                        .suggests((c, b) -> SharedSuggestionProvider.suggestResource(BuiltInRegistries.ITEM.keySet(), b))
                                        .executes(c -> modifierProtection(c, true))))
                        .then(Commands.literal("retirer")
                                .then(Commands.argument("item", StringArgumentType.greedyString())
                                        .suggests((c, b) -> SharedSuggestionProvider.suggest(CitizenNettoyage.config.protection.items, b))
                                        .executes(c -> modifierProtection(c, false)))))
                .then(Commands.literal("discord")
                        .then(Commands.literal("test").executes(Commandes::testDiscord))
                        .then(Commands.literal("url")
                                .then(Commands.argument("lien", StringArgumentType.greedyString())
                                        .executes(Commandes::changerWebhook))))
                .then(Commands.literal("recharger").executes(Commandes::recharger))
        );
    }

    private static MutableComponent titre() {
        return Component.literal("[Citizen Nettoyage] ").withStyle(ChatFormatting.GOLD);
    }

    private static void ok(CommandContext<CommandSourceStack> c, String texte) {
        c.getSource().sendSuccess(() -> titre().append(Component.literal(texte).withStyle(ChatFormatting.YELLOW)), true);
    }

    private static int erreur(CommandContext<CommandSourceStack> c, String texte) {
        c.getSource().sendFailure(titre().append(Component.literal(texte).withStyle(ChatFormatting.RED)));
        return 0;
    }

    private static int aide(CommandContext<CommandSourceStack> c) {
        String[] lignes = {
                "/cnettoyage statut — état du serveur et prochain nettoyage",
                "/cnettoyage lancer [complet] — nettoyer maintenant (complet = + sauvegarde)",
                "/cnettoyage items — retirer seulement les items au sol",
                "/cnettoyage horaires [jour plage] — voir ou changer les horaires",
                "/cnettoyage proteger main|ajouter|retirer|liste — items protégés",
                "/cnettoyage discord url <lien> | test — rapport Discord",
                "/cnettoyage recharger — relire la config"
        };
        c.getSource().sendSuccess(() -> titre().append(Component.literal("Commandes").withStyle(ChatFormatting.YELLOW)), false);
        for (String l : lignes) {
            c.getSource().sendSuccess(() -> Component.literal(" • " + l).withStyle(ChatFormatting.GRAY), false);
        }
        return 1;
    }

    private static int statut(CommandContext<CommandSourceStack> c) {
        NettoyageConfig config = CitizenNettoyage.config;
        ZonedDateTime maintenant = Horaires.maintenant(config);
        boolean ouvert = Horaires.estOuvert(config, maintenant);
        Runtime rt = Runtime.getRuntime();
        long utilisee = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024);
        long max = rt.maxMemory() / (1024 * 1024);

        ok(c, "Serveur " + (ouvert ? "OUVERT" : "FERMÉ") + " — RAM " + utilisee + " / " + max + " Mo");
        if (ouvert) {
            c.getSource().sendSuccess(() -> Component.literal(" Aucun nettoyage automatique pendant l'ouverture.").withStyle(ChatFormatting.GRAY), false);
        } else {
            long dans = Math.max(0, CitizenNettoyage.prochainNettoyage() - System.currentTimeMillis()) / 1000;
            c.getSource().sendSuccess(() -> Component.literal(" Prochain nettoyage dans " + (dans / 60) + " min " + (dans % 60) + " s.").withStyle(ChatFormatting.GRAY), false);
            LocalDateTime prochaine = Horaires.prochaineOuverture(config, maintenant);
            if (prochaine != null) {
                c.getSource().sendSuccess(() -> Component.literal(" Réouverture : " + prochaine.format(AFFICHAGE)).withStyle(ChatFormatting.GRAY), false);
            }
        }
        if (SauvegardeMonde.enCours()) {
            c.getSource().sendSuccess(() -> Component.literal(" Une sauvegarde du monde est en cours.").withStyle(ChatFormatting.AQUA), false);
        }
        c.getSource().sendSuccess(() -> Component.literal(" Discord : " + (RapportDiscord.configure(config) ? "configuré" : "non configuré")).withStyle(ChatFormatting.GRAY), false);
        return 1;
    }

    private static int lancer(CommandContext<CommandSourceStack> c, boolean complet) {
        if (complet && SauvegardeMonde.enCours()) {
            return erreur(c, "Une sauvegarde est déjà en cours, patiente un peu.");
        }
        ok(c, complet ? "Nettoyage complet lancé (avec sauvegarde)…" : "Nettoyage lancé…");
        CommandSourceStack source = c.getSource();
        CitizenNettoyage.lancerCycle(source.getServer(), complet, msg -> source.sendSuccess(() -> msg, false));
        return 1;
    }

    private static int itemsSeulement(CommandContext<CommandSourceStack> c) {
        Nettoyeur.Resultat res = Nettoyeur.nettoyer(c.getSource().getServer(), CitizenNettoyage.config, true);
        ok(c, res.items + " items retirés du sol (" + res.itemsProteges + " protégés).");
        return 1;
    }

    private static int afficherHoraires(CommandContext<CommandSourceStack> c) {
        ok(c, "Horaires d'ouverture (" + CitizenNettoyage.config.fuseau + ") :");
        for (String jour : Horaires.JOURS) {
            String plage = CitizenNettoyage.config.horaires.getOrDefault(jour, "ferme");
            c.getSource().sendSuccess(() -> Component.literal(" • " + jour + " : " + plage).withStyle(ChatFormatting.GRAY), false);
        }
        return 1;
    }

    private static int changerHoraire(CommandContext<CommandSourceStack> c) {
        String jourTexte = StringArgumentType.getString(c, "jour");
        String plage = StringArgumentType.getString(c, "plage").trim();
        DayOfWeek jour = Horaires.jourDepuisNom(jourTexte);
        if (jour == null) return erreur(c, "Jour inconnu : " + jourTexte + " (LUNDI … DIMANCHE)");
        if (!Horaires.plageValide(plage)) return erreur(c, "Plage invalide. Exemple : 19:00-00:30 ou ferme");
        CitizenNettoyage.config.horaires.put(Horaires.nomJour(jour), plage.equalsIgnoreCase("ferme") ? "ferme" : plage);
        CitizenNettoyage.config.sauver();
        ok(c, Horaires.nomJour(jour) + " → " + plage);
        return 1;
    }

    private static int protegerMain(CommandContext<CommandSourceStack> c) {
        ServerPlayer joueur = c.getSource().getPlayer();
        if (joueur == null) return erreur(c, "Commande à faire en jeu.");
        ItemStack stack = joueur.getMainHandItem();
        if (stack.isEmpty()) return erreur(c, "Tu n'as rien en main.");
        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        if (!CitizenNettoyage.config.protection.items.contains(id)) {
            CitizenNettoyage.config.protection.items.add(id);
            CitizenNettoyage.config.sauver();
        }
        ok(c, id + " est maintenant protégé.");
        return 1;
    }

    private static int modifierProtection(CommandContext<CommandSourceStack> c, boolean ajouter) {
        String id = StringArgumentType.getString(c, "item").trim();
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null) return erreur(c, "ID invalide : " + id);
        id = rl.toString();
        if (ajouter) {
            if (!BuiltInRegistries.ITEM.containsKey(rl)) return erreur(c, "Item inconnu : " + id);
            if (!CitizenNettoyage.config.protection.items.contains(id)) CitizenNettoyage.config.protection.items.add(id);
            CitizenNettoyage.config.sauver();
            ok(c, id + " est maintenant protégé.");
        } else {
            if (!CitizenNettoyage.config.protection.items.remove(id)) return erreur(c, id + " n'était pas dans la liste.");
            CitizenNettoyage.config.sauver();
            ok(c, id + " n'est plus protégé.");
        }
        return 1;
    }

    private static int listeProtection(CommandContext<CommandSourceStack> c) {
        NettoyageConfig.Protection p = CitizenNettoyage.config.protection;
        ok(c, "Protégés automatiquement :");
        c.getSource().sendSuccess(() -> Component.literal(" • Mods commençant par : " + String.join(", ", p.prefixesMods)).withStyle(ChatFormatting.GRAY), false);
        c.getSource().sendSuccess(() -> Component.literal(" • Renommés : " + (p.itemsRenommes ? "oui" : "non")
                + " | Enchantés : " + (p.itemsEnchantes ? "oui" : "non")
                + " | Conteneurs pleins : " + (p.conteneursPleins ? "oui" : "non")).withStyle(ChatFormatting.GRAY), false);
        c.getSource().sendSuccess(() -> Component.literal(" • Items : " + (p.items.isEmpty() ? "aucun" : String.join(", ", p.items))).withStyle(ChatFormatting.GRAY), false);
        return 1;
    }

    private static int changerWebhook(CommandContext<CommandSourceStack> c) {
        String lien = StringArgumentType.getString(c, "lien").trim();
        String ancien = CitizenNettoyage.config.discord.webhook;
        CitizenNettoyage.config.discord.webhook = lien;
        if (!RapportDiscord.configure(CitizenNettoyage.config)) {
            CitizenNettoyage.config.discord.webhook = ancien;
            return erreur(c, "Ce n'est pas un lien de webhook Discord valide.");
        }
        CitizenNettoyage.config.sauver();
        ok(c, "Webhook Discord enregistré. Fais /cnettoyage discord test pour vérifier.");
        return 1;
    }

    private static int testDiscord(CommandContext<CommandSourceStack> c) {
        if (!RapportDiscord.configure(CitizenNettoyage.config)) return erreur(c, "Aucun webhook configuré.");
        RapportDiscord.envoyer(CitizenNettoyage.config, "🧹 Test du rapport de nettoyage",
                new String[][]{{"État", "Le rapport Discord fonctionne."}}, false);
        ok(c, "Message de test envoyé sur Discord.");
        return 1;
    }

    private static int recharger(CommandContext<CommandSourceStack> c) {
        CitizenNettoyage.config = NettoyageConfig.charger();
        ok(c, "Configuration rechargée.");
        return 1;
    }
}
