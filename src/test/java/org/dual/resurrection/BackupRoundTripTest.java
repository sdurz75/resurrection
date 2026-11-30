package org.dual.resurrection;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;

import com.trenolab.hexa.core.backup.domain.ExportOptions;
import com.trenolab.hexa.core.backup.domain.ImportOptions;
import com.trenolab.hexa.core.backup.port.in.IBackupExport;
import com.trenolab.hexa.core.backup.port.in.IBackupImport;
import com.trenolab.hexa.core.kernel.migration.SchemaMigrations;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;

/**
 * Export e import (profilo {@code backup}) sulle tabelle {@code rs_*}: cibi, porzioni, alimenti di riferimento con nomi tradotti (indici trigram su
 * {@code rs_fold}) tornano com'erano, con la ricerca tollerante ancora funzionante e le identity riallineate.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {"spring.ai.openai.api-key=", "spring.datasource.hikari.maximum-pool-size=2", "spring.datasource.hikari.minimum-idle=0"})
@ActiveProfiles("backup")
class BackupRoundTripTest {

    @Autowired
    private IBackupExport exporter;
    @Autowired
    private IBackupImport importer;
    @Autowired
    private JdbcClient jdbc;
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

        exporter.export(new ExportOptions(dir.resolve("backup.zip"), false));

        jdbc.sql("delete from rs_food where id = :id").param("id", food).update();
        assertThat(jdbc.sql("select count(*) from rs_food_portion where food_id = :id").param("id", food).query(Long.class).single()).isZero();

        importer.importFrom(new ImportOptions(dir.resolve("backup.zip"), true));

        assertThat(jdbc.sql("select name from rs_food where id = :id").param("id", food).query(String.class).single()).isEqualTo("Pane integrale");
        assertThat(jdbc.sql("select label from rs_food_portion where food_id = :id").param("id", food).query(String.class).single()).isEqualTo("1 fetta");
        assertThat(jdbc.sql("select count(*) from rs_food where rs_fold(name) % rs_fold('pane integrale')").query(Long.class).single())
                .as("la ricerca tollerante funziona dopo l'import").isEqualTo(1);
        long next = jdbc.sql("""
                insert into rs_food (owner_key, name, basis_unit, kcal_100, protein_100, carbs_100, fat_100, sat_fat_100, created_at, updated_at)
                values ('local', 'Latte', 'ML', 40, 3, 5, 1, 0.5, now(), now()) returning id""").query(Long.class).single();
        assertThat(next).as("l'identity riparte oltre gli id importati").isGreaterThan(food);
    }
}
