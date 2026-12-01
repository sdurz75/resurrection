package org.dual.resurrection.intake.domain;

import java.math.BigDecimal;
import org.dual.resurrection.food.domain.Nutrients;

/**
 * L'esito (o l'anteprima) del ricalcolo dei consumi di un cibo: quanti consumi cambiano ({@code changed}), quanti restano uguali ({@code unchanged}), quanti
 * si saltano perche' l'unita' registrata non e' quella attuale del cibo ({@code skippedUnit}) e di quanto cambiano i totali ({@code delta}, nuovo meno vecchio).
 */
public record RecalcPreview(int changed, int unchanged, int skippedUnit, Nutrients delta) {

    public RecalcPreview {
        delta = delta == null ? Nutrients.ZERO : delta;
    }

    public BigDecimal kcalDelta() {
        return delta.kcal();
    }

    /** Vero se almeno un consumo cambia. */
    public boolean hasChanges() {
        return changed > 0;
    }
}
