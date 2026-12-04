package org.dual.resurrection.intake.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.dual.resurrection.food.domain.Food;
import org.dual.resurrection.food.domain.FoodDraft;
import org.dual.resurrection.food.domain.FoodSource;
import org.dual.resurrection.food.domain.FoodUnit;
import org.dual.resurrection.food.domain.Nutrients;
import org.dual.resurrection.food.port.in.IFoods;
import org.dual.resurrection.intake.domain.Intake;
import org.dual.resurrection.intake.domain.IntakeSource;
import org.dual.resurrection.intake.domain.RecalcPreview;
import org.dual.resurrection.intake.port.in.IIntakeLog;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Il ricalcolo dei consumi di un cibo dopo la modifica dei suoi valori: anteprima, applicazione, righe che restano com'erano. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class IntakeRecalculationTest {

    @Autowired
    private IFoods foods;

    @Autowired
    private IIntakeLog intake;

    @Autowired
    private MockMvc mockMvc;

    private Food pasta(String kcal) {
        return foods.save(new FoodDraft(null, "Pasta", FoodUnit.G, nutrients(kcal), FoodSource.MANUAL, null));
    }

    private static Nutrients nutrients(String kcal) {
        return new Nutrients(new BigDecimal(kcal), new BigDecimal("12"), new BigDecimal("72"), new BigDecimal("1.5"), new BigDecimal("0.3"));
    }

    private Food edit(Food food, String kcal) {
        return foods.save(new FoodDraft(food.getId(), food.getName(), food.getUnit(), nutrients(kcal), FoodSource.MANUAL, null));
    }

    @Test
    void editingAFoodLeavesTheEntriesAsTheyWereUntilRecalculated() {
        Food pasta = pasta("350");
        Intake entry = intake.logFood(pasta.getId(), new BigDecimal("100"), null, IntakeSource.UI);

        edit(pasta, "400");

        assertThat(intake.day(intake.today())).extracting(Intake::nutrients).extracting(Nutrients::kcal).containsExactly(new BigDecimal("350.00"));
        assertThat(entry.getFoodId()).isEqualTo(pasta.getId());
    }

    @Test
    void thePreviewWritesNothingAndTheApplyUsesTheSameCount() {
        Food pasta = pasta("350");
        intake.logFood(pasta.getId(), new BigDecimal("100"), null, IntakeSource.UI);
        intake.logFood(pasta.getId(), new BigDecimal("50"), null, IntakeSource.UI);
        edit(pasta, "400");
        LocalDate today = intake.today();

        RecalcPreview preview = intake.previewRecalculation(pasta.getId(), today, today);

        assertThat(preview.changed()).isEqualTo(2);
        assertThat(preview.kcalDelta()).isEqualByComparingTo("75");
        assertThat(intake.totals(today).total().kcal()).isEqualByComparingTo("525");

        RecalcPreview applied = intake.recalculate(pasta.getId(), today, today);

        assertThat(applied.changed()).isEqualTo(2);
        assertThat(applied.kcalDelta()).isEqualByComparingTo("75");
        assertThat(intake.totals(today).total().kcal()).isEqualByComparingTo("600");
        // idempotente: una seconda applicazione non trova piu' niente da cambiare
        assertThat(intake.recalculate(pasta.getId(), today, today).changed()).isZero();
        assertThat(intake.recalculate(pasta.getId(), today, today).unchanged()).isEqualTo(2);
    }

    @Test
    void entriesBeforeTheChosenDayAndCustomEntriesAreNotTouched() {
        Food pasta = pasta("350");
        intake.logFood(pasta.getId(), new BigDecimal("100"), java.time.Instant.now().minus(java.time.Duration.ofDays(10)), IntakeSource.UI);
        intake.logCustom("Pasta di casa", new BigDecimal("100"), FoodUnit.G, nutrients("350"), null, null, IntakeSource.UI);
        edit(pasta, "400");

        RecalcPreview applied = intake.recalculate(pasta.getId(), intake.today(), intake.today());

        assertThat(applied.changed()).isZero();
        assertThat(intake.totals(intake.today().minusDays(10)).total().kcal()).isEqualByComparingTo("350");
        assertThat(intake.totals(intake.today()).total().kcal()).isEqualByComparingTo("350");
    }

    @Test
    void anEntryWithADifferentUnitIsSkippedAndCounted() {
        Food drink = foods.save(new FoodDraft(null, "Bevanda", FoodUnit.ML, nutrients("40"), FoodSource.MANUAL, null));
        intake.logFood(drink.getId(), new BigDecimal("200"), null, IntakeSource.UI);
        foods.save(new FoodDraft(drink.getId(), "Bevanda", FoodUnit.G, nutrients("45"), FoodSource.MANUAL, null));

        RecalcPreview applied = intake.recalculate(drink.getId(), intake.today(), intake.today());

        assertThat(applied.skippedUnit()).isEqualTo(1);
        assertThat(applied.changed()).isZero();
        assertThat(intake.totals(intake.today()).total().kcal()).isEqualByComparingTo("80");
    }

    @Test
    void thePageShowsThePreviewAndThePostRedirectsWithTheOutcome() throws Exception {
        Food pasta = pasta("350");
        intake.logFood(pasta.getId(), new BigDecimal("100"), null, IntakeSource.UI);
        edit(pasta, "400");
        String today = intake.today().toString();

        String empty = mockMvc.perform(get("/foods/" + pasta.getId() + "/recalculate")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(empty).contains("Ricalcola i consumi di Pasta", "name=\"from\"").doesNotContain("Anteprima</h2>");

        String preview = mockMvc.perform(get("/foods/" + pasta.getId() + "/recalculate").param("from", today)).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsString();
        assertThat(preview).contains("1 consumo cambia", "Aggiorna 1 consumo", "50 kcal");

        mockMvc.perform(post("/foods/" + pasta.getId() + "/recalculate").param("from", today))
                .andExpect(redirectedUrl("/foods/" + pasta.getId() + "/recalculate?from=" + today + "&to=" + today + "&done=1"));
        assertThat(intake.totals(intake.today()).total().kcal()).isEqualByComparingTo("400");
    }

    @Test
    void changingOnlyTheFiberRecalculatesTheEntriesAndShowsTheFiberDelta() throws Exception {
        Food oats = foods.save(new FoodDraft(null, "Avena", FoodUnit.G, withFiber("2"), FoodSource.MANUAL, null));
        intake.logFood(oats.getId(), new BigDecimal("100"), null, IntakeSource.UI);
        foods.save(new FoodDraft(oats.getId(), "Avena", FoodUnit.G, withFiber("10"), FoodSource.MANUAL, null));
        LocalDate today = intake.today();

        RecalcPreview preview = intake.previewRecalculation(oats.getId(), today, today);

        assertThat(preview.changed()).isEqualTo(1);
        assertThat(preview.delta().fiber()).isEqualByComparingTo("8");
        String page = mockMvc.perform(get("/foods/" + oats.getId() + "/recalculate").param("from", today.toString())).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsString();
        assertThat(page).contains("Variazione delle fibre: 8,0 g");

        intake.recalculate(oats.getId(), today, today);

        assertThat(intake.totals(today).total().fiber()).isEqualByComparingTo("10");
        assertThat(intake.recalculate(oats.getId(), today, today).changed()).isZero();
    }

    private static Nutrients withFiber(String fiber) {
        return new Nutrients(new BigDecimal("370"), new BigDecimal("13"), new BigDecimal("60"), new BigDecimal("7"), new BigDecimal("1.2"), new BigDecimal(fiber));
    }

    @Test
    void theFoodPageEditsTheValuesAndOptionallyContinuesToTheRecalculationPreview() throws Exception {
        Food pasta = pasta("350");
        intake.logFood(pasta.getId(), new BigDecimal("100"), null, IntakeSource.UI);
        String today = intake.today().toString();

        String page = mockMvc.perform(get("/foods/" + pasta.getId())).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(page).contains("action=\"/foods/" + pasta.getId() + "/values\"", "name=\"fiber\"").doesNotContain("/recalculate");

        mockMvc.perform(post("/foods/" + pasta.getId() + "/values").param("kcal", "400").param("protein", "12").param("carbs", "72").param("fat", "1,5")
                        .param("satFat", "0.3").param("fiber", "3,5"))
                .andExpect(redirectedUrl("/foods/" + pasta.getId() + "?saved=1"));
        assertThat(foods.find(pasta.getId()).orElseThrow().per100().fiber()).isEqualByComparingTo("3.5");
        assertThat(intake.totals(intake.today()).total().kcal()).isEqualByComparingTo("350");

        mockMvc.perform(post("/foods/" + pasta.getId() + "/values").param("kcal", "410").param("protein", "12").param("carbs", "72").param("fat", "1.5")
                        .param("satFat", "0.3").param("from", today))
                .andExpect(redirectedUrl("/foods/" + pasta.getId() + "/recalculate?from=" + today));
        mockMvc.perform(post("/foods/" + pasta.getId() + "/values").param("kcal", "410").param("protein", "12").param("carbs", "72").param("fat", "1.5")
                        .param("satFat", "0.3").param("from", today).param("to", today))
                .andExpect(redirectedUrl("/foods/" + pasta.getId() + "/recalculate?from=" + today + "&to=" + today));
        assertThat(foods.find(pasta.getId()).orElseThrow().per100().fiber()).isNull();
    }

    @Test
    void invalidValuesFromTheFoodPageAreRejectedWithoutSaving() throws Exception {
        Food pasta = pasta("350");

        String body = mockMvc.perform(post("/foods/" + pasta.getId() + "/values").param("kcal", "abc").param("protein", "12").param("carbs", "72")
                        .param("fat", "1.5").param("satFat", "0.3"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(body).contains("role=\"alert\"");
        assertThat(foods.find(pasta.getId()).orElseThrow().per100().kcal()).isEqualByComparingTo("350");
    }

    @Test
    void thePeriodBoundsTheRecalculationOnBothSides() {
        Food pasta = pasta("350");
        java.time.Instant now = java.time.Instant.now();
        intake.logFood(pasta.getId(), new BigDecimal("100"), now.minus(java.time.Duration.ofDays(5)), IntakeSource.UI);
        intake.logFood(pasta.getId(), new BigDecimal("100"), now.minus(java.time.Duration.ofDays(3)), IntakeSource.UI);
        intake.logFood(pasta.getId(), new BigDecimal("100"), now, IntakeSource.UI);
        edit(pasta, "400");
        LocalDate today = intake.today();

        RecalcPreview applied = intake.recalculate(pasta.getId(), today.minusDays(4), today.minusDays(1));

        assertThat(applied.changed()).isEqualTo(1);
        assertThat(intake.totals(today.minusDays(5)).total().kcal()).isEqualByComparingTo("350");
        assertThat(intake.totals(today.minusDays(3)).total().kcal()).isEqualByComparingTo("400");
        assertThat(intake.totals(today).total().kcal()).isEqualByComparingTo("350");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> intake.recalculate(pasta.getId(), today, today.minusDays(1)))
                .isInstanceOf(org.dual.resurrection.intake.domain.IntakeRejectedException.class);
    }

    @Test
    void aFutureOrInvalidDayIsRejected() throws Exception {
        Food pasta = pasta("350");

        String body = mockMvc.perform(get("/foods/" + pasta.getId() + "/recalculate").param("from", "2999-01-01")).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsString();
        assertThat(body).contains("Indica un giorno valido");
        mockMvc.perform(post("/foods/" + pasta.getId() + "/recalculate").param("from", "boh"))
                .andExpect(redirectedUrl("/foods/" + pasta.getId() + "/recalculate?from="));
    }
}
