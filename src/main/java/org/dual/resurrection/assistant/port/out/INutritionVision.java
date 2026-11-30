package org.dual.resurrection.assistant.port.out;

import com.trenolab.hexa.core.storage.domain.SourceImage;
import org.dual.resurrection.assistant.domain.LabelReading;
import org.dual.resurrection.assistant.domain.PlateEstimate;

/**
 * Il modello di visione: legge un'etichetta o stima un piatto. Non valida il merito (lo fa il servizio) ma garantisce la forma: campi presenti e numeri.
 * Un rifiuto o una risposta senza la forma attesa e' {@code VisionUnreadableException}.
 */
public interface INutritionVision {

    LabelReading readLabel(SourceImage image, String hint);

    PlateEstimate estimatePlate(SourceImage image, String hint);
}
