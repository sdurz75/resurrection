package org.dual.resurrection.health.port.out;

import java.io.InputStream;
import org.dual.resurrection.health.domain.HealthExport;

/** Legge un export di Health Auto Export: valori gia' aggregati per giorno e convertiti (kcal, kg, km, minuti). Illeggibile = {@code HealthImportException}. */
public interface IHealthExportReader {

    HealthExport read(InputStream json);
}
