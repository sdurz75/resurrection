package org.dual.resurrection.assistant.adapter.in.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import com.trenolab.hexa.ai.chat.domain.ChatTurnContext;
import com.trenolab.hexa.core.events.port.in.ISystemEvents;
import org.dual.resurrection.food.domain.FoodEventSource;
import org.dual.resurrection.food.domain.Nutrients;
import org.dual.resurrection.goal.domain.GoalTargets;
import org.dual.resurrection.goal.port.in.IGoals;
import org.dual.resurrection.intake.domain.DayTotals;
import org.dual.resurrection.intake.port.in.IIntakeLog;
import org.junit.jupiter.api.Test;

/** Il contesto di ogni turno: numeri calcolati dall'app, e un guasto non ferma la chat. */
class TrackerTurnContributorTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 4);

    private final IIntakeLog intake = mock(IIntakeLog.class);
    private final IGoals goals = mock(IGoals.class);
    private final ISystemEvents events = mock(ISystemEvents.class);
    private final TrackerTurnContributor contributor = new TrackerTurnContributor(intake, goals, events);

    @Test
    void theNoteCarriesTodayTheGoalsAndWhatIsLeft() {
        when(intake.today()).thenReturn(TODAY);
        when(intake.totals(TODAY)).thenReturn(new DayTotals(TODAY, new Nutrients(new BigDecimal("1200"), new BigDecimal("60"), new BigDecimal("150"),
                new BigDecimal("40"), new BigDecimal("10"), new BigDecimal("12")), 4));
        when(goals.current()).thenReturn(new GoalTargets(new BigDecimal("2000"), new BigDecimal("100"), new BigDecimal("70")));

        Map<String, Object> context = contributor.contribute(Map.of());

        assertThat(context.get(ChatTurnContext.SYSTEM_NOTES)).isInstanceOf(List.class);
        String note = ((List<?>) context.get(ChatTurnContext.SYSTEM_NOTES)).get(0).toString();
        assertThat(note).contains("today is 2026-12-04 (FRIDAY)", "4 entries, 1200 kcal", "Daily goals: 2000 kcal", "kcal 800", "protein 40 g", "fat (limit) 30 g",
                "fibre 13 g");
    }

    @Test
    void withoutGoalsOnlyTheTotalsAreGiven() {
        when(intake.today()).thenReturn(TODAY);
        when(intake.totals(TODAY)).thenReturn(new DayTotals(TODAY, Nutrients.ZERO, 0));
        when(goals.current()).thenReturn(GoalTargets.NONE);

        String note = ((List<?>) contributor.contribute(Map.of()).get(ChatTurnContext.SYSTEM_NOTES)).get(0).toString();

        assertThat(note).contains("0 entries", "no daily goals");
        assertThat(note).doesNotContain("Left today");
    }

    @Test
    void aFailureIsRecordedAndTheTurnGoesOnWithoutTheNote() {
        RuntimeException boom = new IllegalStateException("db down");
        when(intake.today()).thenThrow(boom);

        assertThat(contributor.contribute(Map.of())).isEmpty();
        verify(events).record(FoodEventSource.TRACKER, "chat.turnContext", boom, null);
    }
}
