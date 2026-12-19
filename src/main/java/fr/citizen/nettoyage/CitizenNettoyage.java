package fr.citizen.nettoyage;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(CitizenNettoyage.MODID)
public class CitizenNettoyage {

    public static final String MODID = "citizennettoyage";
    public static final Logger LOGGER = LoggerFactory.getLogger("CitizenNettoyage");

    public static NettoyageConfig config;
    private static MinecraftServer serveur;

    private static int compteurTicks = 0;
    private static boolean etaitOuvert = true;
    private static long prochainNettoyage = 0;
    private static boolean prochainEstComplet = false;
    private static boolean avertissementFait = false;

    public CitizenNettoyage() {
        NeoForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void onServerStarted(ServerStartedEvent event) {
        serveur = event.getServer();
        config = NettoyageConfig.charger();
        etaitOuvert = true;
        prochainNettoyage = 0;
        LOGGER.info("Citizen Nettoyage prêt (serveur {})",
                Horaires.estOuvert(config, Horaires.maintenant(config)) ? "ouvert" : "fermé");
    }

    @SubscribeEvent
    public void onServerStopping(ServerStoppingEvent event) {
        serveur = null;
    }

    @SubscribeEvent
    public void onRegisterCommands(RegisterCommandsEvent event) {
        Commandes.enregistrer(event.getDispatcher());
    }

    @SubscribeEvent
    public void onServerTick(ServerTickEvent.Post event) {
        if (serveur == null || config == null) return;
        if (++compteurTicks < 20) return;
        compteurTicks = 0;

        long maintenant = System.currentTimeMillis();
        boolean ouvert = Horaires.estOuvert(config, Horaires.maintenant(config));

        if (ouvert) {
            prochainNettoyage = 0;
            etaitOuvert = true;
            return;
        }

        if (etaitOuvert || prochainNettoyage == 0) {
            // Le serveur vient de fermer (ou a démarré pendant la fermeture) : gros nettoyage
            prochainNettoyage = maintenant + Math.max(0, config.delaiApresFermetureMinutes) * 60_000L;
            prochainEstComplet = true;
            avertissementFait = false;
            etaitOuvert = false;
        }

        if (!avertissementFait && maintenant >= prochainNettoyage - 30_000L) {
            avertissementFait = true;
            if (serveur.getPlayerCount() > 0) {
                annoncer(Component.literal("[Citizen] ").withStyle(ChatFormatting.GOLD)
                        .append(Component.literal("Nettoyage du royaume dans 30 secondes : les objets au sol vont disparaître.")
                                .withStyle(ChatFormatting.YELLOW)));
            }
        }

        if (maintenant >= prochainNettoyage) {
            boolean complet = prochainEstComplet;
            prochainEstComplet = false;
            avertissementFait = false;
            prochainNettoyage = maintenant + Math.max(1, config.intervalleNettoyageMinutes) * 60_000L;
            lancerCycle(serveur, complet, null);
        }
    }

    public static long prochainNettoyage() {
        return prochainNettoyage;
    }

    /**
     * Un cycle = nettoyage des entités + mémoire. Le cycle complet ajoute la sauvegarde du monde.
     * Le rapport (chat + Discord) est envoyé à la fin.
     */
    public static void lancerCycle(MinecraftServer server, boolean complet, java.util.function.Consumer<Component> retour) {
        Runtime rt = Runtime.getRuntime();
        long ramAvant = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024);

        Nettoyeur.Resultat res = Nettoyeur.nettoyer(server, config, false);

        if (complet) {
            server.getPlayerList().saveAll();
        }

        if (config.liberationRam) {
            System.gc();
        }
        long ramApres = config.liberationRam ? (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024) : ramAvant;
        long ramMax = rt.maxMemory() / (1024 * 1024);
        long liberee = Math.max(0, ramAvant - ramApres);

        String bilan = res.items + " items, " + res.fleches + " flèches, " + res.orbes + " orbes, "
                + res.monstres + " monstres retirés (" + res.itemsProteges + " items protégés). RAM : "
                + ramAvant + " → " + ramApres + " Mo / " + ramMax + " Mo.";
        LOGGER.info("Nettoyage {} : {}", complet ? "complet" : "léger", bilan);

        if (server.getPlayerCount() > 0) {
            annoncer(Component.literal("[Citizen] ").withStyle(ChatFormatting.GOLD)
                    .append(Component.literal("Le royaume a été nettoyé : " + res.total() + " éléments retirés.")
                            .withStyle(ChatFormatting.YELLOW)));
        }
        if (retour != null) {
            retour.accept(Component.literal(bilan).withStyle(ChatFormatting.GRAY));
        }

        boolean envoyerDiscord = complet || config.discord.chaqueNettoyage;

        if (complet && config.sauvegarde.active) {
            SauvegardeMonde.lancer(server, config, fichier -> {
                if (retour != null) {
                    retour.accept(fichier != null
                            ? Component.literal("Sauvegarde créée : " + fichier).withStyle(ChatFormatting.GREEN)
                            : Component.literal("La sauvegarde a échoué (voir la console).").withStyle(ChatFormatting.RED));
                }
                if (envoyerDiscord) {
                    envoyerRapport(res, ramAvant, ramApres, ramMax, liberee, true,
                            fichier != null ? fichier : "❌ Échec (voir la console)");
                }
            });
        } else {
            if (complet) {
                server.saveEverything(true, true, true);
            }
            if (envoyerDiscord) {
                envoyerRapport(res, ramAvant, ramApres, ramMax, liberee, complet,
                        complet ? "Désactivée" : "—");
            }
        }
    }

    private static void envoyerRapport(Nettoyeur.Resultat res, long avant, long apres, long max, long liberee,
                                       boolean complet, String sauvegarde) {
        RapportDiscord.envoyer(config,
                complet ? "🧹 Nettoyage de fermeture du royaume" : "🧹 Nettoyage du royaume",
                new String[][]{
                        {"Items au sol", res.items + " retirés\n" + res.itemsProteges + " protégés"},
                        {"Flèches", String.valueOf(res.fleches)},
                        {"Orbes d'XP", String.valueOf(res.orbes)},
                        {"Monstres", String.valueOf(res.monstres)},
                        {"Mémoire", avant + " → " + apres + " Mo (" + liberee + " Mo libérés)\nMax : " + max + " Mo"},
                        {"Sauvegarde", sauvegarde}
                },
                sauvegarde.startsWith("❌"));
    }

    private static void annoncer(Component message) {
        if (serveur != null) {
            serveur.getPlayerList().broadcastSystemMessage(message, false);
        }
    }
}
