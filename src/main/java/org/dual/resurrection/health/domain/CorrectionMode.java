package org.dual.resurrection.health.domain;

import java.util.Locale;

/** Come mostrare il consumo dell'orologio: com'e' ({@code RAW}) o corretto con il fattore stimato dal peso ({@code CORRECTED}, {@code WatchCalibration}). */
public enum CorrectionMode {
    RAW,
    CORRECTED;

    /** Il valore del parametro {@code watch} ({@code raw}, {@code corrected}); {@code null} se assente o sconosciuto. */
    public static CorrectionMode parse(String value) {
        if (value == null) {
            return null;
        }
        return switch (value.strip().toLowerCase(Locale.ROOT)) {
            case "raw" -> RAW;
            case "corrected" -> CORRECTED;
            default -> null;
        };
    }

    /** Il valore del parametro {@code watch}. */
    public String param() {
        return name().toLowerCase(Locale.ROOT);
    }
}
