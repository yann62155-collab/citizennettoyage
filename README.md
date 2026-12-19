# Citizen Nettoyage

Mod serveur NeoForge 21.1.215 (Minecraft 1.21.1, Java 21) du serveur **Citizen**.
Il n'est **pas** nécessaire chez les joueurs.

Quand le serveur est **fermé** (selon les horaires), le mod nettoie automatiquement le royaume :

- items au sol (sauf les items protégés)
- flèches plantées, orbes d'XP
- monstres « naturels » de Minecraft (jamais les monstres nommés, en laisse, apprivoisés, les boss, ni les monstres des autres mods)
- libération de la mémoire avec bilan RAM avant/après
- **à la fermeture** : sauvegarde du monde (save-all) puis copie `.zip` dans `backups/citizennettoyage/` (les 7 dernières sont gardées)
- rapport sur un salon Discord

Déroulement : 2 minutes après la fermeture → gros nettoyage + sauvegarde. Puis un nettoyage léger toutes les 30 minutes tant que le serveur reste fermé. Rien n'est fait pendant l'ouverture.
Si des membres du staff sont connectés, ils sont prévenus 30 secondes avant.

## Horaires par défaut

| Jour | Ouverture |
|---|---|
| Lundi → vendredi | 19:00 → 00:30 |
| Samedi, dimanche | 18:00 → 03:00 |

## Items protégés (jamais supprimés)

- tous les items des mods Citizen (ID commençant par `citizen` : écus, clés, lettres, artefacts, lames, runes…)
- items renommés, items enchantés, shulkers/coffres/sacs qui contiennent des objets
- liste modifiable : élytres, étoile du Nether, œuf de dragon, totem, balise, netherite…
- une entité précise peut être protégée avec : `/tag <entité> add citizen_garder`

## Commandes (OP niveau 2)

| Commande | Effet |
|---|---|
| `/cnettoyage statut` | ouvert/fermé, prochain nettoyage, RAM, réouverture |
| `/cnettoyage lancer` | nettoyage maintenant |
| `/cnettoyage lancer complet` | nettoyage + sauvegarde du monde maintenant |
| `/cnettoyage items` | retire seulement les items au sol |
| `/cnettoyage horaires` | affiche les horaires |
| `/cnettoyage horaires SAMEDI 18:00-03:00` | change un jour (`ferme` pour fermer toute la journée) |
| `/cnettoyage proteger main` | protège l'item tenu en main |
| `/cnettoyage proteger ajouter <id>` / `retirer <id>` / `liste` | gère les items protégés |
| `/cnettoyage discord url <lien du webhook>` | salon Discord du rapport |
| `/cnettoyage discord test` | envoie un message de test |
| `/cnettoyage recharger` | relit `config/citizennettoyage.json` |

## Configuration

Tout se règle dans `config/citizennettoyage.json` (créé au premier lancement) : délai après fermeture,
intervalle, ce qui est nettoyé, protections, nombre de sauvegardes gardées, webhook Discord.

Webhook Discord : Paramètres du salon → Intégrations → Webhooks → Nouveau webhook → Copier l'URL.

## Compilation

Le `.jar` est compilé par GitHub Actions à chaque push sur `main` et publié dans les Releases.
En local : `gradle build` → `build/libs/citizennettoyage-1.0.0.jar`.
