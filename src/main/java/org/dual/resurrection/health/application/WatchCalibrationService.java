package org.dual.resurrection.health.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import com.trenolab.hexa.core.authz.domain.MultiUserEnabledEvent;
import com.trenolab.hexa.core.authz.domain.UserDeletedEvent;
import com.trenolab.hexa.core.authz.port.in.IDataScope;
import org.dual.resurrection.health.domain.CalibrationDay;
import org.dual.resurrection.health.domain.CalibrationParams;
import org.dual.resurrection.health.domain.CorrectionMode;
import org.dual.resurrection.health.domain.ExpenditureCorrection;
import org.dual.resurrection.health.domain.HealthDay;
import org.dual.resurrection.health.domain.UserWatchCorrection;
import org.dual.resurrection.health.domain.WatchCalibration;
import org.dual.resurrection.health.port.in.IWatchCalibration;
import org.dual.resurrection.health.port.out.IHealthStore;
import org.dual.resurrection.health.port.out.IWatchCorrectionStore;
import org.dual.resurrection.intake.domain.DayTotals;
import org.dual.resurrection.intake.port.in.IIntakeAnalysis;
import org.dual.resurrection.intake.port.in.IIntakeDayFlags;
import org.dual.resurrection.intake.port.in.IUserZone;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Raccoglie i dati della calibrazione (salute, diario, giorni segnati incompleti) e la calcola a ogni richiesta: e' un calcolo in memoria su al massimo un
 * anno di giorni, e cosi' segue subito ogni import, registrazione o esclusione, senza uno stato da tenere allineato. La scelta raw/corretto segue la vita
 * degli utenti come gli altri dati di salute (vedi {@code HealthOwnership}).
 */
@Service
@EnableConfigurationProperties(WatchCalibrationProperties.class)
public class WatchCalibrationService implements IWatchCalibration {

    /** Quante finestre di stima si leggono prima di {@code from}: una per la prima stima, le altre per tenere il fattore nei buchi. */
    static final int LOOKBACK_WINDOWS = 3;

    private final IHealthStore health;
    private final IIntakeAnalysis intake;
    private final IIntakeDayFlags flags;
    private final IUserZone zone;
    private final IWatchCorrectionStore store;
    private final CalibrationParams params;
    private final Clock clock;

    @Autowired
    WatchCalibrationService(IHealthStore health, IIntakeAnalysis intake, IIntakeDayFlags flags, IUserZone zone, IWatchCorrectionStore store,
                            WatchCalibrationProperties properties) {
        this(health, intake, flags, zone, store, properties.toParams(), Clock.systemUTC());
    }

    WatchCalibrationService(IHealthStore health, IIntakeAnalysis intake, IIntakeDayFlags flags, IUserZone zone, IWatchCorrectionStore store,
                            CalibrationParams params, Clock clock) {
        this.health = health;
        this.intake = intake;
        this.flags = flags;
        this.zone = zone;
        this.store = store;
        this.params = params;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public WatchCalibration.Calibration calibrate(LocalDate from, LocalDate to) {
        LocalDate today = LocalDate.now(clock.withZone(zone.zone()));
        // un anno al massimo (il limite del diario), tenuto dalla FINE: i giorni recenti hanno sempre la loro stima; in un periodo piu' lungo i giorni piu'
        // vecchi prendono la prima stima disponibile
        LocalDate dataTo = minDate(today.minusDays(1), to);
        LocalDate dataFrom = maxDate(from.minusDays((long) LOOKBACK_WINDOWS * params.windowDays()), dataTo.minusDays(IIntakeAnalysis.MAX_DAYS - 1L));
        if (dataTo.isBefore(dataFrom)) {
            return WatchCalibration.Calibration.EMPTY;
        }
        Map<LocalDate, BigDecimal> eaten = new HashMap<>();
        for (DayTotals d : intake.analyze(dataFrom, dataTo).days()) {
            if (d.entries() > 0) {
                eaten.put(d.date(), d.total().kcal());
            }
        }
        Map<LocalDate, HealthDay> healthDays = new HashMap<>();
        health.days(dataFrom, dataTo).forEach(d -> healthDays.put(d.getLocalDate(), d));
        Set<LocalDate> incomplete = flags.incomplete(dataFrom, dataTo);
        List<CalibrationDay> days = new ArrayList<>();
        for (LocalDate d = dataFrom; !d.isAfter(dataTo); d = d.plusDays(1)) {
            days.add(new CalibrationDay(d, eaten.get(d), incomplete.contains(d), healthDays.get(d)));
        }
        return WatchCalibration.calibrate(days, today, dataFrom.plusDays(params.windowDays() - 1L), dataTo, params);
    }

    @Override
    @Transactional(readOnly = true)
    public ExpenditureCorrection correction(LocalDate from, LocalDate to, CorrectionMode mode) {
        if (mode != CorrectionMode.CORRECTED) {
            return ExpenditureCorrection.RAW;
        }
        WatchCalibration.Calibration calibration = calibrate(from, to);
        return calibration.available() ? calibration : ExpenditureCorrection.RAW;
    }

    @Override
    @Transactional(readOnly = true)
    public CorrectionMode preferred() {
        return store.findMine().map(UserWatchCorrection::mode).orElse(CorrectionMode.CORRECTED);
    }

    @Override
    @Transactional
    public void prefer(CorrectionMode mode) {
        UserWatchCorrection row = store.findMine().orElseGet(store::newForMe);
        if (row.mode() != mode) {
            row.update(mode);
            store.save(row);
        }
    }

    private static LocalDate minDate(LocalDate a, LocalDate b) {
        return a.isBefore(b) ? a : b;
    }

    private static LocalDate maxDate(LocalDate a, LocalDate b) {
        return a.isAfter(b) ? a : b;
    }

    @EventListener
    @Transactional
    void onMultiUserEnabled(MultiUserEnabledEvent event) {
        store.reassignOwner(IDataScope.LOCAL_OWNER, event.userId());
    }

    @EventListener
    @Order(60)
    @Transactional
    void onUserDeleted(UserDeletedEvent event) {
        store.deleteByOwner(event.userId());
    }
}
