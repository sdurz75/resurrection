package org.dual.resurrection.assistant.adapter.in.ai;

import java.util.List;
import java.util.Map;
import com.trenolab.hexa.ai.chat.domain.ChatTurnContext;
import com.trenolab.hexa.ai.chat.port.in.IChatTurnContributor;
import com.trenolab.hexa.core.events.port.in.ISystemEvents;
import org.dual.resurrection.food.domain.FoodEventSource;
import org.dual.resurrection.goal.port.in.IGoals;
import org.dual.resurrection.intake.port.in.IIntakeLog;
import org.springframework.stereotype.Component;

/**
 * Il contesto di ogni turno: data di oggi, obiettivi, totale gia' registrato e quanto resta. Va nel system prompt come nota del turno
 * ({@code ChatTurnContext#SYSTEM_NOTES}), cosi' la domanda piu' comune («quanto mi resta oggi?») non costa nessuna chiamata di strumenti. Sono numeri
 * dell'app, mai testo della persona: nessun dato libero entra nel prompt. Gira sul thread della richiesta, quindi per la persona che scrive; un guasto non
 * ferma il turno (si risponde senza la nota).
 */
@Component
class TrackerTurnContributor implements IChatTurnContributor {

    private final IIntakeLog intake;
    private final IGoals goals;
    private final ISystemEvents systemEvents;

    TrackerTurnContributor(IIntakeLog intake, IGoals goals, ISystemEvents systemEvents) {
        this.intake = intake;
        this.goals = goals;
        this.systemEvents = systemEvents;
    }

    @Override
    public Map<String, Object> contribute(Map<String, Object> clientSettings) {
        try {
            var today = intake.today();
            return Map.of(ChatTurnContext.SYSTEM_NOTES, List.of(DayFacts.note(today, goals.current(), intake.totals(today))));
        } catch (RuntimeException e) {
            systemEvents.record(FoodEventSource.TRACKER, "chat.turnContext", e, null);
            return Map.of();
        }
    }
}
