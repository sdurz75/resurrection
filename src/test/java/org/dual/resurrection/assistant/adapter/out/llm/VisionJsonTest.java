package org.dual.resurrection.assistant.adapter.out.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.dual.resurrection.assistant.domain.LabelReading;
import org.dual.resurrection.assistant.domain.PlateEstimate;
import org.dual.resurrection.assistant.domain.VisionUnreadableException;
import org.dual.resurrection.food.domain.FoodUnit;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/** La risposta del modello di visione e' testo libero: si legge in modo rigoroso, con le conversioni fatte dal codice. */
class VisionJsonTest {

    private final VisionJson json = new VisionJson(JsonMapper.builder().build());

    @Test
    void readsAPer100LabelInsideCodeFencesWithCommaDecimals() {
        LabelReading reading = json.label("""
                Here it is:
                ```json
                {"readable": true, "productName": "Yogurt greco", "unit": "g", "basis": "per100", "servingAmount": null,
                 "kcal": 97, "kj": null, "protein": "9,0", "carbs": 3.9, "fat": 5, "saturatedFat": 3.2}
                ```""");

        assertThat(reading.productName()).isEqualTo("Yogurt greco");
        assertThat(reading.unit()).isEqualTo(FoodUnit.G);
        assertThat(reading.per100().protein()).isEqualByComparingTo("9");
        assertThat(reading.per100().kcal()).isEqualByComparingTo("97");
    }

    @Test
    void convertsPerServingValuesAndKilojoulesInCode() {
        LabelReading reading = json.label("""
                {"readable": true, "productName": null, "unit": "ml", "basis": "perServing", "servingAmount": 250,
                 "kcal": null, "kj": 418.4, "protein": 8, "carbs": 12, "fat": 4, "saturatedFat": 2.5}""");

        // 418,4 kJ = 100 kcal per 250 ml -> 40 kcal per 100 ml; 8 g per 250 ml -> 3,2 g per 100 ml
        assertThat(reading.unit()).isEqualTo(FoodUnit.ML);
        assertThat(reading.per100().kcal()).isEqualByComparingTo("40");
        assertThat(reading.per100().protein()).isEqualByComparingTo("3.2");
        assertThat(reading.per100().satFat()).isEqualByComparingTo("1");
    }

    @Test
    void anUnreadableLabelOrAMissingValueIsAnExpectedOutcome() {
        assertThatThrownBy(() -> json.label("{\"readable\": false, \"reason\": \"blurry\"}")).isInstanceOf(VisionUnreadableException.class)
                .hasMessageContaining("blurry");
        assertThatThrownBy(() -> json.label("{\"readable\": true, \"unit\": \"g\", \"kcal\": 100, \"protein\": 1, \"carbs\": 1, \"fat\": 1}"))
                .isInstanceOf(VisionUnreadableException.class).hasMessageContaining("saturatedFat");
        assertThatThrownBy(() -> json.label("I cannot see a label.")).isInstanceOf(VisionUnreadableException.class);
        assertThatThrownBy(() -> json.label("{\"readable\": true, \"kcal\": -5, \"protein\": 1, \"carbs\": 1, \"fat\": 1, \"saturatedFat\": 0}"))
                .isInstanceOf(VisionUnreadableException.class).hasMessageContaining("negative");
    }

    @Test
    void readsThePlateComponentsAsPer100Values() {
        PlateEstimate estimate = json.plate("""
                {"recognizable": true, "title": "Pasta al pomodoro", "components": [
                  {"name": "pasta", "unit": "g", "quantity": 180, "kcal": 158, "protein": 5.8, "carbs": 31, "fat": 0.9, "saturatedFat": 0.2},
                  {"name": "olio", "unit": "ml", "quantity": 10, "kcal": 884, "protein": 0, "carbs": 0, "fat": 100, "saturatedFat": 14}]}""");

        assertThat(estimate.title()).isEqualTo("Pasta al pomodoro");
        assertThat(estimate.components()).hasSize(2);
        assertThat(estimate.components().get(1).unit()).isEqualTo(FoodUnit.ML);
        assertThat(estimate.components().get(0).quantity()).isEqualByComparingTo("180");
    }

    @Test
    void anUnrecognisablePlateIsAnExpectedOutcome() {
        assertThatThrownBy(() -> json.plate("{\"recognizable\": false, \"reason\": \"not food\"}")).isInstanceOf(VisionUnreadableException.class);
        assertThatThrownBy(() -> json.plate("{\"recognizable\": true, \"components\": []}")).isInstanceOf(VisionUnreadableException.class);
    }
}
