package org.dual.resurrection.health;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;

/** Un export di Health Auto Export INVENTATO, con la stessa forma di uno vero (mai dati reali nei test). */
public final class AutoExportFixtures {

    private AutoExportFixtures() {
    }

    public static InputStream sample() {
        return AutoExportFixtures.class.getResourceAsStream("/health/auto-export-sample.json");
    }

    public static byte[] sampleBytes() {
        try (InputStream in = sample()) {
            return in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
