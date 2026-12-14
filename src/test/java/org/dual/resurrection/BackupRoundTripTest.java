package org.dual.resurrection;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

import com.trenolab.hexa.core.backup.domain.ExportOptions;
import com.trenolab.hexa.core.backup.domain.ImportOptions;
import com.trenolab.hexa.core.backup.port.in.IBackupExport;
import com.trenolab.hexa.core.backup.port.in.IBackupImport;
import com.trenolab.hexa.core.backup.domain.ExportResult;
import com.trenolab.hexa.core.backup.domain.ImportResult;
import com.trenolab.hexa.core.kernel.migration.SchemaMigrations;
import com.trenolab.hexa.core.storage.domain.UploadedFile;
import com.trenolab.hexa.core.storage.port.in.IImageStorageService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Export e import (profilo {@code backup}) sulle tabelle {@code rs_*}: cibi, porzioni, alimenti di riferimento con nomi tradotti (indici trigram su
 * {@code rs_fold}) tornano com'erano, con la ricerca tollerante ancora funzionante e le identity riallineate. La foto di un cibo
 * ({@code rs_food.photo_filename}, dichiarata da {@code TrackerBlobReferences}) viaggia nell'archivio e, cancellati riga e file, torna con gli
 * stessi byte; lo storage dei test e' una cartella temporanea, mai {@code ./data/images}.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {"spring.ai.openai.api-key=", "spring.datasource.hikari.maximum-pool-size=2", "spring.datasource.hikari.minimum-idle=0"})
@ActiveProfiles("backup")
class BackupRoundTripTest {

    private static final Path IMAGES_DIR = createImagesDir();

    private static Path createImagesDir() {
        try {
            return Files.createTempDirectory("resurrection-backup-images");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @DynamicPropertySource
    static void storage(DynamicPropertyRegistry registry) {
        registry.add("storage.type", () -> "local");
        registry.add("storage.images-dir", IMAGES_DIR::toString);
    }

    @Autowired
    private IBackupExport exporter;
    @Autowired
    private IBackupImport importer;
    @Autowired
    private JdbcClient jdbc;
    @Autowired
    private IImageStorageService storage;
    @Autowired
    private javax.sql.DataSource dataSource;

    /** Il database dei test e' condiviso con gli altri test: il round-trip non deve lasciare righe sue. */
    private void cleanUp() {
        jdbc.sql("delete from rs_food where owner_key = 'local' and name in ('Pane integrale', 'Latte')").update();
    }

    @Test
    void exportDeleteImportBringsBackTheTrackerTables(@TempDir Path dir) {
        // il contesto del backup non migra: si porta lo schema (librerie e app) all'ultima versione, idempotente
        ClassLoader loader = getClass().getClassLoader();
        var app = org.flywaydb.core.Flyway.configure(loader).dataSource(dataSource);
        SchemaMigrations.forApp(app, SchemaMigrations.discover(loader));
        SchemaMigrations.migrateLibraries(app.load().getConfiguration(), loader, null);
        app.load().migrate();
        cleanUp();
        try {
            roundTrip(dir);
        } finally {
            cleanUp();
        }
    }

    private void roundTrip(Path dir) {
        long food = jdbc.sql("""
                insert into rs_food (owner_key, name, basis_unit, kcal_100, protein_100, carbs_100, fat_100, sat_fat_100, created_at, updated_at)
                values ('local', 'Pane integrale', 'G', 250, 9, 45, 3, 0.5, now(), now()) returning id""").query(Long.class).single();
        jdbc.sql("insert into rs_food_portion (food_id, label, amount) values (:f, '1 fetta', 30)").param("f", food).update();
        byte[] photo = png();
        String filename = storage.storeUpload(UploadedFile.of("pane.png", photo));
        jdbc.sql("update rs_food set photo_filename = :n where id = :id").param("n", filename).param("id", food).update();
        assertThat(storage.size(filename)).as("la foto e' nello storage prima dell'export").hasValue(photo.length);

        ExportResult exported = exporter.export(new ExportOptions(dir.resolve("backup.zip"), false));
        assertThat(exported.blobs()).as("l'export include la foto referenziata").isEqualTo(1);
        assertThat(exported.missingBlobs()).isEmpty();

        jdbc.sql("delete from rs_food where id = :id").param("id", food).update();
        storage.delete(filename);
        assertThat(storage.size(filename)).as("foto e riga cancellate prima dell'import").isEmpty();
        assertThat(jdbc.sql("select count(*) from rs_food_portion where food_id = :id").param("id", food).query(Long.class).single()).isZero();

        ImportResult imported = importer.importFrom(new ImportOptions(dir.resolve("backup.zip"), true));
        assertThat(imported.blobsRestored()).as("l'import riscrive la foto").isEqualTo(1);
        assertThat(imported.missingBlobs()).isEmpty();

        assertThat(jdbc.sql("select photo_filename from rs_food where id = :id").param("id", food).query(String.class).single())
                .as("la riga punta ancora allo stesso file").isEqualTo(filename);
        assertThat(readAll(filename)).as("la foto torna con gli stessi byte").isEqualTo(photo);
        assertThat(jdbc.sql("select name from rs_food where id = :id").param("id", food).query(String.class).single()).isEqualTo("Pane integrale");
        assertThat(jdbc.sql("select label from rs_food_portion where food_id = :id").param("id", food).query(String.class).single()).isEqualTo("1 fetta");
        assertThat(jdbc.sql("select count(*) from rs_food where rs_fold(name) % rs_fold('pane integrale')").query(Long.class).single())
                .as("la ricerca tollerante funziona dopo l'import").isEqualTo(1);
        long next = jdbc.sql("""
                insert into rs_food (owner_key, name, basis_unit, kcal_100, protein_100, carbs_100, fat_100, sat_fat_100, created_at, updated_at)
                values ('local', 'Latte', 'ML', 40, 3, 5, 1, 0.5, now(), now()) returning id""").query(Long.class).single();
        assertThat(next).as("l'identity riparte oltre gli id importati").isGreaterThan(food);
    }

    private byte[] readAll(String filename) {
        try (InputStream in = storage.openRange(filename, 0, storage.size(filename).orElseThrow())) {
            return in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Un PNG vero (lo storage controlla che sia un'immagine), con pixel diversi tra loro per non avere un contenuto banale. */
    private static byte[] png() {
        BufferedImage image = new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB);
        for (int x = 0; x < 8; x++) {
            for (int y = 0; y < 8; y++) {
                image.setRGB(x, y, (x * 31) << 16 | (y * 17) << 8 | (x * y));
            }
        }
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(image, "png", out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
