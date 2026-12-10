package org.dual.resurrection.health.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.dual.resurrection.health.domain.CalibrationParams;
import org.dual.resurrection.health.domain.DayQuality;
import org.dual.resurrection.health.domain.HealthDay;
import org.dual.resurrection.health.domain.WeightEnergyLink;
import org.dual.resurrection.health.port.in.IWeightEnergy;
import org.dual.resurrection.health.port.out.IHealthStore;
import org.dual.resurrection.intake.domain.DayTotals;
import org.dual.resurrection.intake.port.in.IIntakeAnalysis;
import org.dual.resurrection.intake.port.in.IIntakeDayFlags;
import org.dual.resurrection.intake.port.in.IUserZone;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Raccoglie diario, giorni segnati incompleti e dati di salute di un periodo e li passa a {@code WeightEnergyLink}; calcola a ogni richiesta (in memoria,
 * al massimo un anno), come la calibrazione. Le soglie del peso sono quelle di {@code app.watch-calibration.*}. Il consumo e' quello GREZZO dell'orologio
 * (giorni che contano per {@code DayQuality}): quello corretto coincide col peso per costruzione e non direbbe nulla.
 */
@Service
class WeightEnergyService implements IWeightEnergy {

    private final IHealthStore health;
    private final IIntakeAnalysis intake;
    private final IIntakeDayFlags flags;
    private final IUserZone zone;
    private final CalibrationParams params;
    private final Clock clock;

    @Autowired
    WeightEnergyService(IHealthStore health, IIntakeAnalysis intake, IIntakeDayFlags flags, IUserZone zone, WatchCalibrationProperties properties) {
        this(health, intake, flags, zone, properties.toParams(), Clock.systemUTC());
    }

    WeightEnergyService(IHealthStore health, IIntakeAnalysis intake, IIntakeDayFlags flags, IUserZone zone, CalibrationParams params, Clock clock) {
        this.health = health;
        this.intake = intake;
        this.flags = flags;
        this.zone = zone;
        this.params = params;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public WeightEnergyLink.Result link(LocalDate from, LocalDate to) {
        LocalDate today = LocalDate.now(clock.withZone(zone.zone()));
        if (from.isAfter(to)) {
            // il diario rifiuta l'inizio dopo la fine con il suo messaggio
            intake.analyze(from, to);
        }
        // oggi e' in corso e non entra mai; il tetto di un anno lo applica il diario
        LocalDate end = to.isBefore(today) ? to : today.minusDays(1);
        if (end.isBefore(from)) {
            return WeightEnergyLink.analyze(from, end, List.of(), params);
        }
        Map<LocalDate, BigDecimal> eaten = new HashMap<>();
        for (DayTotals d : intake.analyze(from, end).days()) {
            if (d.entries() > 0) {
                eaten.put(d.date(), d.total().kcal());
            }
        }
        Set<LocalDate> incomplete = flags.incomplete(from, end);
        Map<LocalDate, HealthDay> healthDays = new HashMap<>();
        health.days(from, end).forEach(d -> healthDays.put(d.getLocalDate(), d));
        DayQuality.Typical typical = DayQuality.typical(health.days(today.minusDays(60), today.minusDays(1)));
        List<WeightEnergyLink.Day> days = new ArrayList<>();
        for (LocalDate d = from; !d.isAfter(end); d = d.plusDays(1)) {
            HealthDay h = healthDays.get(d);
            BigDecimal kcal = incomplete.contains(d) ? null : eaten.get(d);
            BigDecimal burned = h != null && DayQuality.counts(h, typical) ? h.expenditureKcal() : null;
            days.add(new WeightEnergyLink.Day(d, kcal == null ? null : kcal.doubleValue(), h == null || h.getWeightKg() == null ? null
                    : h.getWeightKg().doubleValue(), burned == null ? null : burned.doubleValue()));
        }
        return WeightEnergyLink.analyze(from, end, days, params);
    }
}
