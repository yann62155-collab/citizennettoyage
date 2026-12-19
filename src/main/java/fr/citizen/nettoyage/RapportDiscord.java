package fr.citizen.nettoyage;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;

public final class RapportDiscord {

    private static final HttpClient CLIENT = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private static final int OR_ANCIEN = 0xB8902F;
    private static final int ROUGE_SOMBRE = 0x8B1E1E;

    private RapportDiscord() {}

    public static boolean configure(NettoyageConfig config) {
        String url = config.discord.webhook;
        return url != null && (url.startsWith("https://discord.com/api/webhooks/")
                || url.startsWith("https://discordapp.com/api/webhooks/")
                || url.startsWith("https://ptb.discord.com/api/webhooks/")
                || url.startsWith("https://canary.discord.com/api/webhooks/"));
    }

    public static void envoyer(NettoyageConfig config, String titre, String[][] champs, boolean erreur) {
        if (!configure(config)) return;

        JsonObject embed = new JsonObject();
        embed.addProperty("title", titre);
        embed.addProperty("color", erreur ? ROUGE_SOMBRE : OR_ANCIEN);
        embed.addProperty("timestamp", Instant.now().toString());
        JsonArray fields = new JsonArray();
        for (String[] c : champs) {
            JsonObject f = new JsonObject();
            f.addProperty("name", c[0]);
            f.addProperty("value", c[1]);
            f.addProperty("inline", true);
            fields.add(f);
        }
        embed.add("fields", fields);
        JsonObject footer = new JsonObject();
        footer.addProperty("text", "CITIZEN SAISON 2");
        embed.add("footer", footer);

        JsonObject corps = new JsonObject();
        corps.addProperty("username", "Citizen • Nettoyage");
        JsonArray embeds = new JsonArray();
        embeds.add(embed);
        corps.add("embeds", embeds);

        HttpRequest req = HttpRequest.newBuilder(URI.create(config.discord.webhook))
                .timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(corps.toString()))
                .build();
        CLIENT.sendAsync(req, HttpResponse.BodyHandlers.discarding()).whenComplete((r, e) -> {
            if (e != null) {
                CitizenNettoyage.LOGGER.warn("Rapport Discord non envoyé : {}", e.getMessage());
            } else if (r.statusCode() >= 300) {
                CitizenNettoyage.LOGGER.warn("Discord a refusé le rapport (code {})", r.statusCode());
            }
        });
    }
}
