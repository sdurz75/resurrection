package org.dual.resurrection.assistant.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;
import org.dual.resurrection.assistant.domain.ProposalKind;
import org.dual.resurrection.assistant.domain.ProposalLine;
import org.dual.resurrection.assistant.domain.ProposalStatus;
import org.dual.resurrection.assistant.domain.ProposalView;
import org.dual.resurrection.assistant.port.in.IProposals;
import org.dual.resurrection.food.domain.FoodSource;
import org.dual.resurrection.food.domain.FoodUnit;
import org.dual.resurrection.food.domain.Nutrients;
import org.dual.resurrection.food.port.in.IFoods;
import org.dual.resurrection.intake.port.in.IIntakeLog;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Accettare una proposta la applica una volta sola, dalla chat (bottone htmx) come dalla pagina Oggi. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ProposalFlowTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private IProposals proposals;

    @Autowired
    private IFoods foods;

    @Autowired
    private IIntakeLog intake;

    @Autowired
    private org.dual.resurrection.meal.port.in.IMeals meals;

    private static Nutrients n(String kcal, String protein, String carbs, String fat, String satFat) {
        return new Nutrients(new BigDecimal(kcal), new BigDecimal(protein), new BigDecimal(carbs), new BigDecimal(fat), new BigDecimal(satFat));
    }

    private ProposalView plate() {
        return proposals.propose(ProposalKind.INTAKE, "Pasta al pomodoro", null, List.of(
                new ProposalLine("pasta cotta", null, FoodUnit.G, new BigDecimal("200"), n("158", "5.8", "31", "0.9", "0.2"), FoodSource.AI, null),
                new ProposalLine("olio", null, FoodUnit.ML, new BigDecimal("10"), n("884", "0", "0", "100", "14"), FoodSource.AI, null)));
    }

    @Test
    void acceptingTwiceAppliesOnceAndTheTodayPageIsToldToRefresh() throws Exception {
        ProposalView view = plate();
        // 200 g x 158 / 100 = 316 kcal + 10 ml x 884 / 100 = 88,4 kcal
        assertThat(view.total().kcal()).isEqualByComparingTo("404.4");

        mockMvc.perform(post("/proposals/" + view.proposal().getId() + "/accept").header("HX-Request", "true"))
                .andExpect(status().isOk()).andExpect(header().string("HX-Trigger", "tracker-changed"));
        mockMvc.perform(post("/proposals/" + view.proposal().getId() + "/accept").header("HX-Request", "true")).andExpect(status().isOk());

        assertThat(intake.day(intake.today())).hasSize(2).allSatisfy(entry -> {
            assertThat(entry.getFoodId()).isNull();
            assertThat(entry.getMealName()).isEqualTo("Pasta al pomodoro");
        });
        assertThat(intake.totals(intake.today()).total().kcal()).isEqualByComparingTo("404.4");
        assertThat(proposals.find(view.proposal().getId())).get().satisfies(p -> assertThat(p.proposal().getStatus()).isEqualTo(ProposalStatus.ACCEPTED));
    }

    /** I due bottoni della chat restano cliccabili entrambi: la decisione opposta e' un 409 con un toast, cosi' il bottone non dice il falso. */
    @Test
    void aDecidedProposalRefusesTheOppositeDecision() throws Exception {
        ProposalView dismissed = plate();
        mockMvc.perform(post("/proposals/" + dismissed.proposal().getId() + "/dismiss").header("HX-Request", "true")).andExpect(status().isOk());
        mockMvc.perform(post("/proposals/" + dismissed.proposal().getId() + "/dismiss").header("HX-Request", "true")).andExpect(status().isOk());
        var accept = mockMvc.perform(post("/proposals/" + dismissed.proposal().getId() + "/accept").header("HX-Request", "true"))
                .andExpect(status().isConflict()).andReturn().getResponse();
        assertThat(accept.getHeader("HX-Trigger")).contains("system-toast", "scartata");
        assertThat(intake.day(intake.today())).isEmpty();

        ProposalView accepted = plate();
        mockMvc.perform(post("/proposals/" + accepted.proposal().getId() + "/accept").header("HX-Request", "true")).andExpect(status().isOk());
        mockMvc.perform(post("/proposals/" + accepted.proposal().getId() + "/dismiss").header("HX-Request", "true")).andExpect(status().isConflict());
        assertThat(intake.day(intake.today())).hasSize(2);
    }

    /** Una stima confermata piu' tardi finisce nel momento in cui e' nata, non in quello della conferma. */
    @Test
    void aProposalThatLogsFixesItsMomentWhenItIsCreated() {
        ProposalView intakeProposal = plate();
        ProposalView foodOnly = proposals.propose(ProposalKind.FOOD, "Farro", null,
                List.of(new ProposalLine("Farro", null, FoodUnit.G, null, n("335", "15", "67", "2.5", "0.4"), FoodSource.AI, null)));
        ProposalView foodAndLog = proposals.propose(ProposalKind.FOOD, "Orzo", null,
                List.of(new ProposalLine("Orzo", null, FoodUnit.G, new BigDecimal("70"), n("319", "10", "70", "1.5", "0.3"), FoodSource.AI, null)));

        assertThat(intakeProposal.proposal().getEatenAt()).isNotNull();
        assertThat(foodAndLog.proposal().getEatenAt()).isNotNull();
        assertThat(foodOnly.proposal().getEatenAt()).isNull();
    }

    /**
     * Senza la transazione del test: l'accettazione deve annullare davvero la sua (anche il passaggio ad ACCEPTED), come in produzione. Pulisce a mano: i
     * test condividono il database.
     */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void aFoodWhoseNameAlreadyExistsIsRefusedWithAToastAndStaysPending() throws Exception {
        ProposalView first = proposals.propose(ProposalKind.FOOD, "Latte", null,
                List.of(new ProposalLine("Latte", null, FoodUnit.ML, null, n("64", "3.3", "4.9", "3.6", "2.3"), FoodSource.WEB, "https://example.org/latte")));
        proposals.accept(first.proposal().getId());
        ProposalView second = proposals.propose(ProposalKind.FOOD, "Latte", null,
                List.of(new ProposalLine("Latte", null, FoodUnit.ML, null, n("46", "3.4", "5", "1.6", "1"), FoodSource.WEB, null)));

        var response = mockMvc.perform(post("/proposals/" + second.proposal().getId() + "/accept").header("HX-Request", "true"))
                .andExpect(status().isUnprocessableContent()).andReturn().getResponse();

        assertThat(response.getHeader("HX-Trigger")).contains("system-toast", "un cibo con questo nome");
        assertThat(foods.search("latte", 10)).hasSize(1);
        assertThat(proposals.find(second.proposal().getId())).get().satisfies(p -> assertThat(p.proposal().getStatus()).isEqualTo(ProposalStatus.PENDING));

        proposals.dismiss(second.proposal().getId());
        foods.search("latte", 10).forEach(food -> foods.delete(food.getId()));
    }

    @Test
    void anUnknownProposalIsNotFound() throws Exception {
        mockMvc.perform(post("/proposals/999999/accept").header("HX-Request", "true")).andExpect(status().isNotFound());
    }

    @Test
    void theTodayPageListsThePendingProposals() throws Exception {
        plate();
        proposals.propose(ProposalKind.FOOD, "Farro perlato", null,
                List.of(new ProposalLine("Farro perlato", null, FoodUnit.G, null, n("335", "15", "67", "2.5", "0.4"), FoodSource.WEB, "https://example.org/farro")));

        String fragment = mockMvc.perform(get("/today/proposals").header("HX-Request", "true")).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString();

        assertThat(fragment).contains("Da confermare", "Pasta al pomodoro", "2 componenti stimati", "404", "Farro perlato", "Nuovo cibo per l&#39;elenco",
                "hx-trigger=\"tracker-changed from:body, refresh-list from:body\"");
    }

    @Test
    void aPortionAndAMealProposalAreAppliedOnceAndNeverLogAnything() throws Exception {
        var food = foods.save(new org.dual.resurrection.food.domain.FoodDraft(null, "Farro", FoodUnit.G, n("335", "15", "67", "2.5", "0.4"), FoodSource.MANUAL, null));
        ProposalView portion = proposals.propose(ProposalKind.PORTION, "Farro: 1 tazza", null, List.of(new ProposalLine("Farro", food.getId(), FoodUnit.G, null,
                food.per100(), food.getSource(), null, new org.dual.resurrection.assistant.domain.ProposalPortion("1 tazza", new BigDecimal("70")))));
        ProposalView meal = proposals.propose(ProposalKind.MEAL, "Farro e basta", null, List.of(new ProposalLine("Farro", food.getId(), FoodUnit.G,
                new BigDecimal("70"), food.per100(), food.getSource(), null)));
        assertThat(portion.proposal().getEatenAt()).isNull();
        assertThat(meal.proposal().getEatenAt()).isNull();

        for (ProposalView v : List.of(portion, meal)) {
            mockMvc.perform(post("/proposals/" + v.proposal().getId() + "/accept").header("HX-Request", "true")).andExpect(status().isOk());
            mockMvc.perform(post("/proposals/" + v.proposal().getId() + "/accept").header("HX-Request", "true")).andExpect(status().isOk());
        }

        assertThat(foods.portions(food.getId())).singleElement().satisfies(p -> assertThat(p.getLabel()).isEqualTo("1 tazza"));
        assertThat(meals.list()).singleElement().satisfies(m -> assertThat(m.meal().getName()).isEqualTo("Farro e basta"));
        assertThat(intake.day(intake.today())).isEmpty();
        mockMvc.perform(get("/today/proposals").header("HX-Request", "true")).andExpect(status().isOk());
    }

    @Test
    void aPortionOrMealProposalNeedsAnExistingFood() {
        Nutrients farro = n("335", "15", "67", "2.5", "0.4");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> proposals.propose(ProposalKind.PORTION, "x", null, List.of(new ProposalLine("Farro", null, FoodUnit.G, null,
                farro, FoodSource.MANUAL, null, new org.dual.resurrection.assistant.domain.ProposalPortion("1 tazza", new BigDecimal("70"))))))
                .isInstanceOf(org.dual.resurrection.assistant.domain.ProposalRejectedException.class);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> proposals.propose(ProposalKind.MEAL, "x", null, List.of(new ProposalLine("Farro", null, FoodUnit.G,
                new BigDecimal("70"), farro, FoodSource.MANUAL, null)))).isInstanceOf(org.dual.resurrection.assistant.domain.ProposalRejectedException.class);
    }
}
