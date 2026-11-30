package org.dual.resurrection.assistant.adapter.out.llm;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import org.dual.resurrection.assistant.domain.LabelReading;
import org.dual.resurrection.assistant.domain.PlateComponent;
import org.dual.resurrection.assistant.domain.PlateEstimate;
import org.dual.resurrection.assistant.domain.VisionUnreadableException;
import org.dual.resurrection.food.domain.FoodUnit;
import org.dual.resurrection.food.domain.Nutrients;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Lettura RIGOROSA della risposta del modello di visione (testo libero di {@code ILlmOneShot}, a cui la guida chiede un oggetto JSON). Tollera i recinti di
 * codice e la virgola decimale; rifiuta campi mancanti, numeri non leggibili o negativi. Le conversioni (kJ -> kcal) le fa il codice, non il modello. Il merito
 * (valori possibili per 100) lo controlla il servizio.
 */
final class VisionJson {

    private static final BigDecimal KJ_PER_KCAL = new BigDecimal("4.184");

    private final ObjectMapper mapper;

    VisionJson(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    LabelReading label(String raw) {
        JsonNode root = object(raw);
        if (!root.path("readable").asBoolean(false)) {
            throw new VisionUnreadableException("No readable nutrition label in the photo" + reason(root));
        }
        FoodUnit unit = unit(root);
        boolean perServing = "perServing".equalsIgnoreCase(root.path("basis").asString(""));
        BigDecimal serving = perServing ? number(root, "servingAmount") : null;
        return new LabelReading(text(root, "productName"), unit, nutrients(root), serving);
    }

    PlateEstimate plate(String raw) {
        JsonNode root = object(raw);
        if (!root.path("recognizable").asBoolean(false)) {
            throw new VisionUnreadableException("No food recognisable in the photo" + reason(root));
        }
        JsonNode components = root.path("components");
        if (!components.isArray() || components.size() == 0) {
            throw new VisionUnreadableException("No food recognisable in the photo.");
        }
        List<PlateComponent> out = new ArrayList<>();
        for (int i = 0; i < components.size(); i++) {
            JsonNode c = components.get(i);
            String name = text(c, "name");
            if (name == null) {
                throw new VisionUnreadableException("A component of the estimate has no name.");
            }
            out.add(new PlateComponent(name, unit(c), number(c, "quantity"), nutrients(c)));
        }
        return new PlateEstimate(text(root, "title"), out);
    }

    private Nutrients nutrients(JsonNode node) {
        BigDecimal kcal = optionalNumber(node, "kcal");
        if (kcal == null) {
            BigDecimal kj = optionalNumber(node, "kj");
            if (kj == null) {
                throw new VisionUnreadableException("The energy value could not be read.");
            }
            kcal = kj.divide(KJ_PER_KCAL, 2, RoundingMode.HALF_UP);
        }
        return new Nutrients(kcal, number(node, "protein"), number(node, "carbs"), number(node, "fat"), number(node, "saturatedFat"),
                optionalNumber(node, "fiber"));
    }

    private JsonNode object(String raw) {
        if (raw == null) {
            throw new VisionUnreadableException("Empty answer from the vision model.");
        }
        int start = raw.indexOf('{');
        int end = raw.lastIndexOf('}');
        if (start < 0 || end <= start) {
            throw new VisionUnreadableException("The vision model did not answer with the expected data.");
        }
        try {
            JsonNode root = mapper.readTree(raw.substring(start, end + 1));
            if (root == null || !root.isObject()) {
                throw new VisionUnreadableException("The vision model did not answer with the expected data.");
            }
            return root;
        } catch (JacksonException e) {
            throw new VisionUnreadableException("The vision model did not answer with the expected data.");
        }
    }

    private static FoodUnit unit(JsonNode node) {
        String unit = node.path("unit").asString("g").strip().toLowerCase();
        return switch (unit) {
            case "ml", "millilitre", "milliliter", "l" -> FoodUnit.ML;
            default -> FoodUnit.G;
        };
    }

    private static BigDecimal number(JsonNode node, String field) {
        BigDecimal value = optionalNumber(node, field);
        if (value == null) {
            throw new VisionUnreadableException("The value \"" + field + "\" could not be read.");
        }
        return value;
    }

    private static BigDecimal optionalNumber(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        if (!value.isNumber() && !value.isString()) {
            throw new VisionUnreadableException("The value \"" + field + "\" is not a number.");
        }
        String text = value.asString("").strip().replace(',', '.');
        if (text.isEmpty()) {
            return null;
        }
        try {
            BigDecimal parsed = new BigDecimal(text);
            if (parsed.signum() < 0) {
                throw new VisionUnreadableException("The value \"" + field + "\" is negative.");
            }
            return parsed;
        } catch (NumberFormatException e) {
            throw new VisionUnreadableException("The value \"" + field + "\" is not a number.");
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull() || !value.isString()) {
            return null;
        }
        String text = value.asString("").strip();
        return text.isEmpty() ? null : text.substring(0, Math.min(text.length(), 160));
    }

    private static String reason(JsonNode root) {
        String reason = text(root, "reason");
        return reason == null ? "." : ": " + reason;
    }
}
