package org.dual.resurrection.assistant.adapter.in.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import com.trenolab.hexa.ai.chat.domain.ChatAction;
import com.trenolab.hexa.ai.chat.domain.ChatPart;
import com.trenolab.hexa.ai.chat.domain.ChatTurnContext;
import com.trenolab.hexa.ai.chat.domain.ChatTurnResult;
import com.trenolab.hexa.ai.chat.domain.FileRef;
import com.trenolab.hexa.core.storage.domain.UploadedFile;
import com.trenolab.hexa.core.storage.port.in.IImageStorageService;
import org.dual.resurrection.assistant.domain.LabelReading;
import org.dual.resurrection.assistant.domain.ProposalKind;
import org.dual.resurrection.assistant.domain.ProposalView;
import org.dual.resurrection.assistant.domain.VisionUnreadableException;
import org.dual.resurrection.assistant.port.in.IProposals;
import org.dual.resurrection.assistant.port.out.INutritionVision;
import org.dual.resurrection.food.domain.Food;
import org.dual.resurrection.food.domain.FoodDraft;
import org.dual.resurrection.food.domain.FoodSource;
import org.dual.resurrection.food.domain.FoodUnit;
import org.dual.resurrection.food.domain.Nutrients;
import org.dual.resurrection.food.port.in.IFoods;
import org.dual.resurrection.goal.domain.GoalTargets;
import org.dual.resurrection.goal.port.in.IGoals;
import org.dual.resurrection.intake.domain.IntakeSource;
import org.dual.resurrection.intake.port.in.IIntakeLog;
import org.dual.resurrection.meal.port.in.IMeals;
import com.trenolab.hexa.ai.chat.port.in.IChatAttachments;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

/**
 * Il toolkit chiamato come lo chiama la chat (un {@code ToolContext} per turno), su un database vero. Mai il modello vero: la visione e' un mock della porta
 * {@code INutritionVision}.
 */
@SpringBootTest
@Transactional
class TrackerChatToolkitTest {

    /** 1x1 px, PNG vero. */
    private static final byte[] PNG = Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==");

    @Autowired
    private TrackerChatToolkit toolkit;

    @Autowired
    private IFoods foods;

    @Autowired
    private IIntakeLog intake;

    @Autowired
    private IProposals proposals;

    @Autowired
    private IGoals goals;

    @Autowired
    private IMeals meals;

    @Autowired
    private IImageStorageService storage;

    @MockitoBean
    private INutritionVision vision;

    @MockitoBean
    private IChatAttachments chatAttachments;

    private Map<String, Object> turn() {
        Map<String, Object> context = new HashMap<>();
        context.put(ChatTurnContext.CONVERSATION_ID, 1L);
        toolkit.beginTurn(context);
        return context;
    }

    private Food bread() {
        Food bread = foods.save(new FoodDraft(null, "Pane integrale", FoodUnit.G, new Nutrients(new BigDecimal("250"), new BigDecimal("9"),
                new BigDecimal("45"), new BigDecimal("3"), new BigDecimal("0.5")), FoodSource.MANUAL, null));
        foods.savePortion(null, bread.getId(), "1 fetta", new BigDecimal("30"));
        return bread;
    }

    @Test
    void portionsAreMultipliedByTheCodeAndTheSameLogIsNotRepeatedInATurn() {
        Food bread = bread();
        long portionId = foods.portions(bread.getId()).get(0).getId();
        Map<String, Object> context = turn();

        String first = toolkit.logFood(bread.getId(), null, portionId, 2.0, null, null, new ToolContext(context));
        String again = toolkit.logFood(bread.getId(), null, portionId, 2.0, null, null, new ToolContext(context));

        // 2 fette x 30 g = 60 g; 60 g x 250 kcal / 100 = 150 kcal
        assertThat(first).contains("Logged 60 g of Pane integrale", "150 kcal");
        assertThat(again).contains("Already logged");
        assertThat(intake.day(intake.today())).hasSize(1);

        ChatTurnResult result = new ChatTurnResult();
        toolkit.endTurn(context, result);
        assertThat(result.parts()).extracting(ChatPart::type).containsExactly(ChatPart.ACTIONS);
        @SuppressWarnings("unchecked")
        List<ChatAction> undo = (List<ChatAction>) result.parts().get(0).data().get("actions");
        assertThat(undo).singleElement().satisfies(action -> assertThat(action.url()).matches("/intake/\\d+/delete"));
    }

    @Test
    void unpromptedTurnsAndRegenerationsWithHintsDoNotWrite() {
        Food bread = bread();
        Map<String, Object> unprompted = turn();
        unprompted.put(ChatTurnContext.UNPROMPTED, true);
        Map<String, Object> regenerated = turn();
        regenerated.put(ChatTurnContext.REGENERATED_WITH_HINTS, true);

        assertThat(toolkit.logFood(bread.getId(), 50.0, null, null, null, null, new ToolContext(unprompted))).contains("not available");
        assertThat(toolkit.logFood(bread.getId(), 50.0, null, null, null, null, new ToolContext(regenerated))).contains("not available");
        assertThat(toolkit.readNutritionLabel(null, null, null, null, null, null, null, null, new ToolContext(unprompted))).contains("Not available");
        assertThat(intake.day(intake.today())).isEmpty();
    }

    @Test
    void aLabelPhotoBecomesAFoodProposalThatIsSavedOnlyOnConfirmation() {
        String filename = storage.storeUpload(UploadedFile.of("etichetta.png", PNG));
        when(vision.readLabel(any(), any())).thenReturn(new LabelReading("Yogurt greco 2%", FoodUnit.G,
                new Nutrients(new BigDecimal("73"), new BigDecimal("10"), new BigDecimal("3.5"), new BigDecimal("2"), new BigDecimal("1.3")), null));
        Map<String, Object> context = turn();
        context.put(ChatTurnContext.ATTACHMENTS, List.of(new FileRef("/images/" + filename, "etichetta.png", "image")));

        String answer = toolkit.readNutritionLabel(null, 150.0, null, null, null, null, null, null, new ToolContext(context));

        assertThat(answer).contains("Yogurt greco 2%", "73 kcal", "NOT saved");
        assertThat(foods.search("yogurt", 10)).isEmpty();
        assertThat(proposals.pending()).singleElement().satisfies(p -> {
            assertThat(p.proposal().getKind()).isEqualTo(ProposalKind.FOOD);
            assertThat(p.items().get(0).getSource()).isEqualTo(FoodSource.LABEL);
        });

        ChatTurnResult result = new ChatTurnResult();
        toolkit.endTurn(context, result);
        assertThat(result.parts()).extracting(ChatPart::type).containsExactly(TrackerProposalPartType.TYPE, ChatPart.ACTIONS);

        proposals.accept(proposals.pending().get(0).proposal().getId());
        assertThat(foods.search("yogurt", 10)).singleElement().satisfies(f -> assertThat(f.getSource()).isEqualTo(FoodSource.LABEL));
        // 150 g x 73 kcal / 100 = 109,5 kcal registrate oggi
        assertThat(intake.totals(intake.today()).total().kcal()).isEqualByComparingTo("109.5");
    }

    @Test
    void aLabelPhotoSentInAnEarlierTurnIsStillReadable() {
        String filename = storage.storeUpload(UploadedFile.of("etichetta.png", PNG));
        when(chatAttachments.recent(1L, null, IChatAttachments.MAX)).thenReturn(List.of(new FileRef("/images/" + filename, "etichetta.png", "image")));
        when(vision.readLabel(any(), any())).thenReturn(new LabelReading("Yogurt greco 2%", FoodUnit.G,
                new Nutrients(new BigDecimal("73"), new BigDecimal("10"), new BigDecimal("3.5"), new BigDecimal("2"), new BigDecimal("1.3")), null));

        // nessun allegato in questo turno: solo un chiarimento a parole
        String answer = toolkit.readNutritionLabel(null, 40.0, null, null, null, null, null, null, new ToolContext(turn()));

        assertThat(answer).contains("Yogurt greco 2%", "NOT saved");
        assertThat(proposals.pending()).hasSize(1);
    }

    @Test
    void withoutAnAttachedImageThePhotoToolsDoNotCallTheModel() {
        String answer = toolkit.estimateMealFromPhoto("pasta", null, null, null, new ToolContext(turn()));

        assertThat(answer).contains("No image was attached");
        verify(vision, never()).estimatePlate(any(), anyString());
    }

    @Test
    void anUnreadablePhotoIsReportedWithoutAProposal() {
        String filename = storage.storeUpload(UploadedFile.of("piatto.png", PNG));
        when(vision.estimatePlate(any(), any())).thenThrow(new VisionUnreadableException("No food recognisable in the photo."));
        Map<String, Object> context = turn();
        context.put(ChatTurnContext.ATTACHMENTS, List.of(new FileRef("/images/" + filename, "piatto.png", "image")));

        assertThat(toolkit.estimateMealFromPhoto(null, null, null, null, new ToolContext(context))).contains("No food recognisable", "describe the meal");
        assertThat(proposals.pending()).isEmpty();
    }

    /** Un cibo proposto senza quantita' non ha totale: la parte della scheda non deve portare valori nulli (ChatPart li rifiuta). */
    @Test
    void aFoodProposedWithoutQuantityGetsItsCardAndButtons() {
        Map<String, Object> context = turn();

        String answer = toolkit.proposeFood("Farro perlato", "g", 335.0, 15.0, 67.0, 2.5, 0.4, null, "https://example.org/farro", null, null, null, null, null, null,
                new ToolContext(context));
        ChatTurnResult result = new ChatTurnResult();
        toolkit.endTurn(context, result);

        assertThat(answer).contains("NOT saved");
        assertThat(result.parts()).extracting(ChatPart::type).containsExactly(TrackerProposalPartType.TYPE, ChatPart.ACTIONS);
        assertThat(result.parts().get(0).data()).doesNotContainKey("totalKcal");
        assertThat(proposals.pending()).singleElement().satisfies(p -> assertThat(p.items().get(0).getSource()).isEqualTo(FoodSource.WEB));
    }

    @Test
    void aPortionOnlyFoodNeedsItsPortionAndIsSavedWithIt() {
        Map<String, Object> context = turn();

        String asked = toolkit.proposeFood("Barretta Zzz", "g", 400.0, 8.0, 50.0, 18.0, 6.0, null, null, null, null, null, true, null, null, new ToolContext(context));
        assertThat(asked).contains("name of its portion");
        asked = toolkit.proposeFood("Barretta Zzz", "g", 400.0, 8.0, 50.0, 18.0, 6.0, null, null, null, null, null, true, "1 barretta", null, new ToolContext(context));
        assertThat(asked).contains("size of its portion");
        assertThat(proposals.pending()).isEmpty();

        toolkit.proposeFood("Barretta Zzz", "g", 400.0, 8.0, 50.0, 18.0, 6.0, null, null, null, null, null, true, "1 barretta", 35.0, new ToolContext(context));
        proposals.accept(proposals.pending().get(0).proposal().getId());

        Food saved = foods.search("Barretta Zzz", 5).get(0);
        assertThat(saved.isLogByWeight()).isFalse();
        assertThat(foods.portions(saved.getId())).singleElement().satisfies(p -> {
            assertThat(p.getLabel()).isEqualTo("1 barretta");
            assertThat(p.getAmount()).isEqualByComparingTo("35");
        });
    }

    @Test
    void aPortionOnlyLabelTakesTheServingSizeFromTheLabelOrAsksForIt() {
        String filename = storage.storeUpload(UploadedFile.of("etichetta.png", PNG));
        Nutrients values = new Nutrients(new BigDecimal("140"), new BigDecimal("3"), new BigDecimal("18"), new BigDecimal("6"), new BigDecimal("2"));
        when(vision.readLabel(any(), any())).thenReturn(new LabelReading("Biscotto Zzz", FoodUnit.G, values, null));
        Map<String, Object> context = turn();
        context.put(ChatTurnContext.ATTACHMENTS, List.of(new FileRef("/images/" + filename, "etichetta.png", "image")));

        assertThat(toolkit.readNutritionLabel(null, null, true, null, null, null, null, null, new ToolContext(context))).contains("name of its portion");
        assertThat(toolkit.readNutritionLabel(null, null, true, "1 biscotto", null, null, null, null, new ToolContext(context))).contains("Ask the user how many g");
        assertThat(proposals.pending()).isEmpty();

        when(vision.readLabel(any(), any())).thenReturn(new LabelReading("Biscotto Zzz", FoodUnit.G, values, new BigDecimal("28")));
        toolkit.readNutritionLabel(null, null, true, "1 biscotto", null, null, null, null, new ToolContext(context));
        proposals.accept(proposals.pending().get(0).proposal().getId());

        Food saved = foods.search("Biscotto Zzz", 5).get(0);
        assertThat(saved.isLogByWeight()).isFalse();
        assertThat(foods.portions(saved.getId())).singleElement().satisfies(p -> assertThat(p.getAmount()).isEqualByComparingTo("28"));
    }

    @Test
    void thePeriodAnalysisReportsAveragesWithoutTheModelDoingMaths() {
        Food bread = bread();
        intake.logFood(bread.getId(), new BigDecimal("100"), intake.today().minusDays(1).atTime(8, 0).atZone(java.time.ZoneId.systemDefault()).toInstant(),
                org.dual.resurrection.intake.domain.IntakeSource.UI);

        String answer = toolkit.analyzePeriod(null, null);

        assertThat(answer).contains("1 of 7 days logged", "current streak 1 days", "250 kcal", "Pane integrale", "no goals");
        assertThat(toolkit.analyzePeriod(intake.today().minusDays(400).toString(), "yesterday")).contains("Invalid period");
    }

    @Test
    void implausibleWebValuesAreRefused() {
        String answer = toolkit.proposeFood("Olio magico", "ml", 2000.0, 0.0, 0.0, 100.0, 14.0, null, "https://example.org/olio", null, null, null, null, null, null,
                new ToolContext(turn()));

        assertThat(answer).contains("Refused");
        assertThat(proposals.pending()).isEmpty();
    }

    // ---------------------------------------------------------------- contesto, correzioni, memoria strutturata

    @Test
    void aPeriodWithNothingLoggedStillReportsTheGoalsAndPointsToTheDaySummary() {
        goals.save(new GoalTargets(new BigDecimal("2000"), new BigDecimal("100"), new BigDecimal("70")));

        String answer = toolkit.analyzePeriod("today", "today");

        assertThat(answer).contains("No logged days to average", "use daySummary", "Daily goals: 2000 kcal");
    }

    @Test
    void aPeriodOfOnlyTodayIsLabelledAsPartialNotAsExcluded() {
        intake.logFood(bread().getId(), new BigDecimal("100"), null, IntakeSource.UI);

        assertThat(toolkit.analyzePeriod("today", "today")).contains("today only: partial").doesNotContain("excluded");
    }

    @Test
    void theDaySummaryReportsTheGoalsAndWhatIsLeftComputedByTheCode() {
        goals.save(new GoalTargets(new BigDecimal("2000"), new BigDecimal("100"), new BigDecimal("70")));
        intake.logFood(bread().getId(), new BigDecimal("200"), null, IntakeSource.UI);

        String answer = toolkit.daySummary("today");

        assertThat(answer).contains("500 kcal", "Daily goals: 2000 kcal", "kcal 1500", "protein 82");
        assertThat(answer).containsPattern("- #\\d+ Pane integrale 200 g");
    }

    @Test
    void recentFoodsListsWhatWasLoggedLast() {
        assertThat(toolkit.recentFoods()).isEqualTo("Nothing has been logged yet.");
        Food bread = bread();
        intake.logFood(bread.getId(), new BigDecimal("60"), null, IntakeSource.UI);

        assertThat(toolkit.recentFoods()).contains("food #" + bread.getId() + " Pane integrale", "last 60 g");
    }

    @Test
    void anEntryQuantityIsCorrectedByTheCodeAndDeletingTwiceIsHarmless() {
        Food bread = bread();
        long id = intake.logFood(bread.getId(), new BigDecimal("100"), null, IntakeSource.CHAT).getId();

        String changed = toolkit.changeEntryQuantity(id, 40.0, null, null, new ToolContext(turn()));
        assertThat(changed).contains("now 40 g", "100 kcal");
        assertThat(intake.find(id).orElseThrow().getQuantity()).isEqualByComparingTo("40");

        Food other = foods.save(new FoodDraft(null, "Latte", FoodUnit.ML, new Nutrients(new BigDecimal("46"), new BigDecimal("3.4"), new BigDecimal("5"),
                new BigDecimal("1.6"), new BigDecimal("1")), FoodSource.MANUAL, null));
        long otherPortion = foods.savePortion(null, other.getId(), "1 bicchiere", new BigDecimal("200")).getId();
        assertThat(toolkit.changeEntryQuantity(id, null, otherPortion, 2.0, new ToolContext(turn()))).contains("does not belong");
        long portion = foods.portions(bread.getId()).get(0).getId();
        assertThat(toolkit.changeEntryQuantity(id, null, portion, 2.0, new ToolContext(turn()))).contains("now 60 g");

        assertThat(toolkit.deleteEntry(id, new ToolContext(turn()))).contains("Deleted Pane integrale");
        assertThat(intake.find(id)).isEmpty();
        assertThat(toolkit.deleteEntry(id, new ToolContext(turn()))).contains("no entry #" + id);
        assertThat(toolkit.changeEntryQuantity(id, 10.0, null, null, new ToolContext(turn()))).contains("no entry #" + id);
    }

    @Test
    void unpromptedTurnsDoNotCorrectTheDiary() {
        Food bread = bread();
        long id = intake.logFood(bread.getId(), new BigDecimal("100"), null, IntakeSource.CHAT).getId();
        Map<String, Object> context = turn();
        context.put(ChatTurnContext.UNPROMPTED, true);

        assertThat(toolkit.deleteEntry(id, new ToolContext(context))).contains("not available");
        assertThat(toolkit.changeEntryQuantity(id, 10.0, null, null, new ToolContext(context))).contains("not available");
        assertThat(intake.find(id)).isPresent();
    }

    @Test
    void aPortionIsOnlyProposedAndSavedOnConfirmationAnExistingOneIsUpdated() {
        Food bread = bread();

        String answer = toolkit.proposePortion(bread.getId(), "1 panino", 80.0, new ToolContext(turn()));

        assertThat(answer).contains("NOT saved yet");
        assertThat(foods.portions(bread.getId())).extracting(p -> p.getLabel()).containsExactly("1 fetta");
        ProposalView proposal = proposals.pending().get(0);
        assertThat(proposal.proposal().getKind()).isEqualTo(ProposalKind.PORTION);
        proposals.accept(proposal.proposal().getId());
        assertThat(foods.portions(bread.getId())).extracting(p -> p.getLabel()).containsExactlyInAnyOrder("1 fetta", "1 panino");

        // stessa porzione e stesso peso: niente da proporre; stesso nome e peso diverso: si aggiorna, senza duplicare
        assertThat(toolkit.proposePortion(bread.getId(), "1 PANINO", 80.0, new ToolContext(turn()))).contains("Nothing to propose");
        toolkit.proposePortion(bread.getId(), "1 PANINO", 90.0, new ToolContext(turn()));
        proposals.accept(proposals.pending().get(0).proposal().getId());
        assertThat(foods.portions(bread.getId())).hasSize(2).filteredOn(p -> p.getLabel().equals("1 panino")).singleElement()
                .satisfies(p -> assertThat(p.getAmount()).isEqualByComparingTo("90"));
        assertThat(toolkit.proposePortion(999999L, "x", 1.0, new ToolContext(turn()))).contains("no food #999999");
    }

    @Test
    void aMealIsProposedFromLoggedEntriesAndSavedOnlyOnConfirmation() {
        Food bread = bread();
        long first = intake.logFood(bread.getId(), new BigDecimal("60"), null, IntakeSource.CHAT).getId();
        long custom = intake.logCustom("Piatto da foto", new BigDecimal("100"), FoodUnit.G, new Nutrients(new BigDecimal("100"), BigDecimal.ONE,
                BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ZERO), null, null, IntakeSource.CHAT).getId();

        assertThat(toolkit.proposeMeal("Colazione", List.of(first, custom), new ToolContext(turn()))).contains("cannot be part of a saved meal");
        assertThat(proposals.pending()).isEmpty();

        String answer = toolkit.proposeMeal("Colazione", List.of(first), new ToolContext(turn()));
        assertThat(answer).contains("Proposed the meal", "150 kcal", "NOT saved yet");
        assertThat(meals.list()).isEmpty();
        ProposalView proposal = proposals.pending().get(0);
        assertThat(proposal.proposal().getKind()).isEqualTo(ProposalKind.MEAL);

        proposals.accept(proposal.proposal().getId());
        assertThat(meals.list()).singleElement().satisfies(m -> assertThat(m.items()).isEqualTo(1));
        assertThat(meals.detail(meals.list().get(0).meal().getId()).orElseThrow().lines()).singleElement()
                .satisfies(l -> assertThat(l.item().getQuantity()).isEqualByComparingTo("60"));

        assertThat(toolkit.proposeMeal("colazione", List.of(first), new ToolContext(turn()))).contains("already exists");
        assertThat(proposals.pending()).isEmpty();
    }
}
