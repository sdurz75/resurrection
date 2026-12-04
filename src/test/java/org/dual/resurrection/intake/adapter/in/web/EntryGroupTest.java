package org.dual.resurrection.intake.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.dual.resurrection.food.domain.FoodUnit;
import org.dual.resurrection.food.domain.Nutrients;
import org.dual.resurrection.intake.domain.Intake;
import org.dual.resurrection.intake.domain.IntakeSource;
import org.junit.jupiter.api.Test;

class EntryGroupTest {

    private static final Instant NOON = Instant.parse("2026-12-01T12:00:00Z");

    private static Intake entry(String food, String meal, Instant at, String kcal) {
        Nutrients n = new Nutrients(new BigDecimal(kcal), BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ZERO, null);
        return new Intake("local", at, LocalDate.of(2026, 12, 1), null, food, null, meal, new BigDecimal("100"), FoodUnit.G, n, IntakeSource.UI);
    }

    @Test
    void mealEntriesWithSameNameAndTimeFormOneGroup() {
        List<EntryGroup> groups = EntryGroup.of(List.of(entry("Pasta", "Pranzo", NOON, "300"), entry("Tonno", "Pranzo", NOON, "100"),
                entry("Mela", null, NOON, "50")));
        assertThat(groups).hasSize(2);
        assertThat(groups.get(0).isMeal()).isTrue();
        assertThat(groups.get(0).items()).hasSize(2);
        assertThat(groups.get(0).total().kcal()).isEqualByComparingTo("400");
        assertThat(groups.get(1).isMeal()).isFalse();
    }

    @Test
    void sameMealNameAtDifferentTimesStaysSeparate() {
        assertThat(EntryGroup.of(List.of(entry("Pasta", "Pranzo", NOON, "300"), entry("Pasta", "Pranzo", NOON.plusSeconds(3600), "300")))).hasSize(2);
    }
}
