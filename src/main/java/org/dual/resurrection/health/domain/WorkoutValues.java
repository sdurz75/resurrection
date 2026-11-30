package org.dual.resurrection.health.domain;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * Un allenamento letto da un export: id di Apple, nome, inizio e fine (con l'offset del dispositivo), durata in minuti, energia in kcal, distanza in km,
 * frequenza media e massima, sforzo 1-10 ({@code null} se manca; {@code effortByUser} = indicato dalla persona, altrimenti stimato).
 */
public record WorkoutValues(String externalId, String name, OffsetDateTime start, OffsetDateTime end, BigDecimal durationMin, BigDecimal activeKcal,
                            BigDecimal totalKcal, BigDecimal distanceKm, BigDecimal avgHr, BigDecimal maxHr, BigDecimal effort, boolean effortByUser) {
}
