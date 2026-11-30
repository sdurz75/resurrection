package org.dual.resurrection.food.adapter.out.events;

import java.util.Arrays;
import java.util.List;
import com.trenolab.hexa.core.events.port.in.IEventSourceCatalog;
import com.trenolab.hexa.core.kernel.EventSource;
import org.dual.resurrection.food.domain.FoodEventSource;
import org.springframework.stereotype.Component;

/** Le sorgenti di eventi del tracker, offerte al routing dei canali di notifica. */
@Component
class TrackerEventSources implements IEventSourceCatalog {

    @Override
    public List<EventSource> sources() {
        return Arrays.asList(FoodEventSource.values());
    }
}
