package fr.citizen.nettoyage;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public final class SauvegardeMonde {

    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm");
    private static volatile boolean enCours = false;

    private SauvegardeMonde() {}

    public static boolean enCours() {
        return enCours;
    }

    /**
     * Sauvegarde le monde puis le compresse en .zip dans un autre thread.
     * Pendant la compression, l'écriture des chunks est suspendue pour avoir une copie propre.
     * Le callback reçoit le nom du fichier créé, ou null en cas d'échec. Il est appelé sur le thread serveur.
     */
    public static void lancer(MinecraftServer server, NettoyageConfig config, Consumer<String> fin) {
        if (enCours) {
            fin.accept(null);
            return;
        }
        enCours = true;

        server.getPlayerList().saveAll();
        server.saveEverything(true, true, true);

        Map<ServerLevel, Boolean> etats = new HashMap<>();
        for (ServerLevel level : server.getAllLevels()) {
            etats.put(level, level.noSave);
            level.noSave = true;
        }

        Path monde = server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
        Path dossier = Path.of(config.sauvegarde.dossier).toAbsolutePath().normalize();
        int garder = Math.max(1, config.sauvegarde.garder);
        String nom = "monde_" + LocalDateTime.now(Horaires.zone(config)).format(FORMAT) + ".zip";

        Thread thread = new Thread(() -> {
            String resultat = null;
            try {
                Files.createDirectories(dossier);
                Path zip = dossier.resolve(nom);
                compresser(monde, zip, dossier);
                nettoyerAnciennes(dossier, garder);
                resultat = nom + " (" + (Files.size(zip) / (1024 * 1024)) + " Mo)";
                CitizenNettoyage.LOGGER.info("Sauvegarde du monde créée : {}", zip);
            } catch (Exception e) {
                CitizenNettoyage.LOGGER.error("Échec de la sauvegarde du monde", e);
            }
            String r = resultat;
            server.execute(() -> {
                for (Map.Entry<ServerLevel, Boolean> etat : etats.entrySet()) {
                    etat.getKey().noSave = etat.getValue();
                }
                enCours = false;
                fin.accept(r);
            });
        }, "CitizenNettoyage-Sauvegarde");
        thread.setDaemon(true);
        thread.start();
    }

    private static void compresser(Path source, Path zip, Path dossierSauvegardes) throws IOException {
        try (OutputStream out = Files.newOutputStream(zip); ZipOutputStream zos = new ZipOutputStream(out)) {
            Files.walkFileTree(source, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                    // Ne jamais zipper les sauvegardes elles-mêmes si le dossier est dans le monde
                    return dir.toAbsolutePath().normalize().startsWith(dossierSauvegardes)
                            ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                    if (file.getFileName().toString().equals("session.lock")) return FileVisitResult.CONTINUE;
                    String chemin = source.relativize(file).toString().replace('\\', '/');
                    zos.putNextEntry(new ZipEntry(chemin));
                    try {
                        Files.copy(file, zos);
                    } catch (IOException e) {
                        CitizenNettoyage.LOGGER.warn("Fichier ignoré dans la sauvegarde : {}", chemin);
                    }
                    zos.closeEntry();
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException exc) {
                    return FileVisitResult.CONTINUE;
                }
            });
        }
    }

    private static void nettoyerAnciennes(Path dossier, int garder) throws IOException {
        List<Path> zips = new ArrayList<>();
        try (Stream<Path> s = Files.list(dossier)) {
            s.filter(p -> p.getFileName().toString().startsWith("monde_") && p.toString().endsWith(".zip"))
                    .forEach(zips::add);
        }
        zips.sort(Comparator.comparing((Path p) -> p.getFileName().toString()).reversed());
        for (int i = garder; i < zips.size(); i++) {
            Files.deleteIfExists(zips.get(i));
        }
    }
}
