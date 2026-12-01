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
import org.dual.resurrection.assistant.domain.VisionUnreadableException;
import org.dual.resurrection.assistant.port.in.IProposals;
import org.dual.resurrection.assistant.port.out.INutritionVision;
import org.dual.resurrection.food.domain.Food;
import org.dual.resurrection.food.domain.FoodDraft;
import org.dual.resurrection.food.domain.FoodSource;
import org.dual.resurrection.food.domain.FoodUnit;
import org.dual.resurrection.food.domain.Nutrients;
import org.dual.resurrection.food.port.in.IFoods;
import org.dual.resurrection.intake.port.in.IIntakeLog;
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
        assertThat(toolkit.analyzePeriod("2026-01-01", "yesterday")).contains("must be between");
    }

    @Test
    void implausibleWebValuesAreRefused() {
        String answer = toolkit.proposeFood("Olio magico", "ml", 2000.0, 0.0, 0.0, 100.0, 14.0, null, "https://example.org/olio", null, null, null, null, null, null,
                new ToolContext(turn()));

        assertThat(answer).contains("Refused");
        assertThat(proposals.pending()).isEmpty();
    }
}
