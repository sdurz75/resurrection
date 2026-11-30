package org.dual.resurrection.assistant.adapter.out.llm;

import com.trenolab.hexa.ai.llm.domain.LlmRefusedException;
import com.trenolab.hexa.ai.llm.port.in.ILlmOneShot;
import com.trenolab.hexa.core.storage.domain.SourceImage;
import org.dual.resurrection.assistant.domain.LabelReading;
import org.dual.resurrection.assistant.domain.PlateEstimate;
import org.dual.resurrection.assistant.domain.VisionUnreadableException;
import org.dual.resurrection.assistant.port.out.INutritionVision;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * Il modello di visione dell'istanza ({@code ILlmOneShot#completeWithImage}: riduce l'immagine, usa il modello di visione e, se rifiuta, il ripiego). Le guide
 * stanno in {@code prompts.properties} ({@code tracker.vision.label-guide}, {@code tracker.vision.plate-guide}) e chiedono un oggetto JSON; la risposta la
 * legge {@code VisionJson}. Un rifiuto del modello e' un esito atteso. Gli altri guasti risalgono a chi chiama, che li registra.
 */
@Component
class LlmNutritionVision implements INutritionVision {

    private final ILlmOneShot oneShot;
    private final VisionJson json;
    private final String labelGuide;
    private final String plateGuide;

    LlmNutritionVision(ILlmOneShot oneShot, ObjectMapper mapper, @Value("${tracker.vision.label-guide}") String labelGuide,
                       @Value("${tracker.vision.plate-guide}") String plateGuide) {
        this.oneShot = oneShot;
        this.json = new VisionJson(mapper);
        this.labelGuide = labelGuide;
        this.plateGuide = plateGuide;
    }

    @Override
    public LabelReading readLabel(SourceImage image, String hint) {
        return json.label(call("tracker-label", labelGuide, hint == null || hint.isBlank() ? "Read the nutrition label." : "Product: " + hint.strip(), image));
    }

    @Override
    public PlateEstimate estimatePlate(SourceImage image, String hint) {
        return json.plate(call("tracker-plate", plateGuide, hint == null || hint.isBlank() ? "Estimate this meal." : "The user says: " + hint.strip(), image));
    }

    private String call(String operation, String guide, String text, SourceImage image) {
        try {
            return oneShot.completeWithImage(operation, guide, text, image);
        } catch (LlmRefusedException e) {
            throw new VisionUnreadableException("The vision model declined to read the photo.");
        }
    }
}
