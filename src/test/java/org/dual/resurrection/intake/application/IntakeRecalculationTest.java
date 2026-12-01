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

        RecalcPreview preview = intake.previewRecalculation(pasta.getId(), today);

        assertThat(preview.changed()).isEqualTo(2);
        assertThat(preview.kcalDelta()).isEqualByComparingTo("75");
        assertThat(intake.totals(today).total().kcal()).isEqualByComparingTo("525");

        RecalcPreview applied = intake.recalculate(pasta.getId(), today);

        assertThat(applied.changed()).isEqualTo(2);
        assertThat(applied.kcalDelta()).isEqualByComparingTo("75");
        assertThat(intake.totals(today).total().kcal()).isEqualByComparingTo("600");
        // idempotente: una seconda applicazione non trova piu' niente da cambiare
        assertThat(intake.recalculate(pasta.getId(), today).changed()).isZero();
        assertThat(intake.recalculate(pasta.getId(), today).unchanged()).isEqualTo(2);
    }

    @Test
    void entriesBeforeTheChosenDayAndCustomEntriesAreNotTouched() {
        Food pasta = pasta("350");
        intake.logFood(pasta.getId(), new BigDecimal("100"), java.time.Instant.now().minus(java.time.Duration.ofDays(10)), IntakeSource.UI);
        intake.logCustom("Pasta di casa", new BigDecimal("100"), FoodUnit.G, nutrients("350"), null, null, IntakeSource.UI);
        edit(pasta, "400");

        RecalcPreview applied = intake.recalculate(pasta.getId(), intake.today());

        assertThat(applied.changed()).isZero();
        assertThat(intake.totals(intake.today().minusDays(10)).total().kcal()).isEqualByComparingTo("350");
        assertThat(intake.totals(intake.today()).total().kcal()).isEqualByComparingTo("350");
    }

    @Test
    void anEntryWithADifferentUnitIsSkippedAndCounted() {
        Food drink = foods.save(new FoodDraft(null, "Bevanda", FoodUnit.ML, nutrients("40"), FoodSource.MANUAL, null));
        intake.logFood(drink.getId(), new BigDecimal("200"), null, IntakeSource.UI);
        foods.save(new FoodDraft(drink.getId(), "Bevanda", FoodUnit.G, nutrients("45"), FoodSource.MANUAL, null));

        RecalcPreview applied = intake.recalculate(drink.getId(), intake.today());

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
                .andExpect(redirectedUrl("/foods/" + pasta.getId() + "/recalculate?from=" + today + "&done=1"));
        assertThat(intake.totals(intake.today()).total().kcal()).isEqualByComparingTo("400");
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
