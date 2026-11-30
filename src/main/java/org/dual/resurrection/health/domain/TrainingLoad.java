package org.dual.resurrection.health.domain;

import java.math.BigDecimal;

/**
 * Il carico di allenamento STIMATO (ispirato alla metrica di Apple, non la stessa): per allenamento sforzo x minuti; media giornaliera degli ultimi 7 giorni
 * contro quella degli ultimi 28. {@code ratio} = 7/28 ({@code null} senza storia sufficiente o senza carico nei 28 giorni). {@code withoutEffort} = allenamenti
 * esclusi perche' senza sforzo (non contati come zero).
 */
public record TrainingLoad(BigDecimal acuteDaily, BigDecimal chronicDaily, BigDecimal ratio, boolean enoughHistory, int withoutEffort) {
}
