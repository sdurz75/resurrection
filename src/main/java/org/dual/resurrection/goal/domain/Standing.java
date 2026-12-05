package org.dual.resurrection.goal.domain;

/** Come sta un valore rispetto al suo obiettivo: {@code OK} (nessun segnale), {@code CRITICAL} (da tenere d'occhio), {@code EXCEEDED} (sforato). */
public enum Standing {
    OK, CRITICAL, EXCEEDED;

    /** Il nome del tono delle tessere ({@code default}, {@code warning}, {@code danger}): rosso solo per lo sforamento, giallo per il critico, nero altrimenti. */
    public String tone() {
        return switch (this) {
            case OK -> "default";
            case CRITICAL -> "warning";
            case EXCEEDED -> "danger";
        };
    }
}
