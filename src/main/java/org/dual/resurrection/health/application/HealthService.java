package org.dual.resurrection.health.application;

import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.dual.resurrection.health.domain.DayQuality;
import org.dual.resurrection.health.domain.DayValues;
import org.dual.resurrection.health.domain.HealthDay;
import org.dual.resurrection.health.domain.HealthExport;
import org.dual.resurrection.health.domain.HealthWorkout;
import org.dual.resurrection.health.domain.ImportSummary;
import org.dual.resurrection.health.domain.TrainingLoad;
import org.dual.resurrection.health.domain.WorkoutValues;
import org.dual.resurrection.intake.domain.Days;
import org.dual.resurrection.intake.port.in.IUserZone;
import org.dual.resurrection.health.port.in.IHealth;
import org.dual.resurrection.health.port.out.IHealthExportReader;
import org.dual.resurrection.health.port.out.IHealthStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class HealthService implements IHealth {

    private final IHealthStore store;
    private final IHealthExportReader reader;
    private final IUserZone zone;
    private final Clock clock;

    @Autowired
    public HealthService(IHealthStore store, IHealthExportReader reader, IUserZone zone) {
        this(store, reader, zone, Clock.systemUTC());
    }

    /** {@code clock} dice solo QUANDO e' adesso; i giorni (e le finestre degli allenamenti) sono quelli del fuso dell'utente ({@code zone}). */
    HealthService(IHealthStore store, IHealthExportReader reader, IUserZone zone, Clock clock) {
        this.store = store;
        this.reader = reader;
        this.zone = zone;
        this.clock = clock;
    }

    /** Prima si legge tutto il file, poi si scrive tutto nella stessa transazione: un file illeggibile non lascia nulla a meta'. */
    @Override
    @Transactional
    public ImportSummary importAutoExport(InputStream json) {
        HealthExport export = reader.read(json);
        Map<LocalDate, HealthDay> existing = store.daysOn(export.days().stream().map(DayValues::date).toList()).stream()
                .collect(Collectors.toMap(HealthDay::getLocalDate, Function.identity()));
        for (DayValues values : export.days()) {
            HealthDay day = existing.getOrDefault(values.date(), store.newDay(values.date()));
            day.merge(values);
            store.saveDay(day);
        }
        Map<String, HealthWorkout> known = store.workoutsWithIds(export.workouts().stream().map(WorkoutValues::externalId).toList()).stream()
                .collect(Collectors.toMap(HealthWorkout::getExternalId, Function.identity()));
        for (WorkoutValues values : export.workouts()) {
            HealthWorkout workout = known.containsKey(values.externalId()) ? known.get(values.externalId()) : store.newWorkout(values.externalId());
            workout.update(values);
            store.saveWorkout(workout);
        }
        List<LocalDate> dates = Stream.concat(export.days().stream().map(DayValues::date), export.workouts().stream().map(w -> w.start().toLocalDate()))
                .sorted().toList();
        return new ImportSummary(export.days().size(), export.workouts().size(), dates.isEmpty() ? null : dates.get(0),
                dates.isEmpty() ? null : dates.get(dates.size() - 1), export.skippedMetrics());
    }

    @Override
    @Transactional(readOnly = true)
    public List<HealthDay> days(LocalDate from, LocalDate to) {
        return store.days(from, to);
    }

    @Override
    @Transactional(readOnly = true)
    public List<HealthWorkout> workouts(LocalDate from, LocalDate to) {
        return store.workouts(Days.start(from, zone.zone()), Days.end(to, zone.zone()));
    }

    @Override
    @Transactional(readOnly = true)
    public DayQuality.Typical typical() {
        LocalDate today = LocalDate.now(clock.withZone(zone.zone()));
        // Oggi e' in corso: non entra nel riferimento.
        return DayQuality.typical(store.days(today.minusDays(60), today.minusDays(1)));
    }

    @Override
    @Transactional
    public void setExclusion(LocalDate date, Boolean excluded) {
        store.daysOn(List.of(date)).forEach(day -> {
            day.setExclusion(excluded);
            store.saveDay(day);
        });
    }

    @Override
    @Transactional(readOnly = true)
    public TrainingLoad trainingLoad() {
        LocalDate today = LocalDate.now(clock.withZone(zone.zone()));
        List<HealthWorkout> last28 = store.workouts(Days.start(today.minusDays(27), zone.zone()), Days.end(today, zone.zone()));
        BigDecimal acute = BigDecimal.ZERO;
        BigDecimal chronic = BigDecimal.ZERO;
        int withoutEffort = 0;
        for (HealthWorkout w : last28) {
            BigDecimal load = w.load();
            if (load == null) {
                withoutEffort++;
                continue;
            }
            chronic = chronic.add(load);
            if (!w.dateIn(zone.zone()).isBefore(today.minusDays(6))) {
                acute = acute.add(load);
            }
        }
        BigDecimal acuteDaily = acute.divide(BigDecimal.valueOf(7), 1, RoundingMode.HALF_UP);
        BigDecimal chronicDaily = chronic.divide(BigDecimal.valueOf(28), 1, RoundingMode.HALF_UP);
        boolean enough = store.firstWorkoutAt().map(first -> !first.atZone(zone.zone()).toLocalDate().isAfter(today.minusDays(27))).orElse(false);
        BigDecimal ratio = enough && chronicDaily.signum() > 0 ? acuteDaily.divide(chronicDaily, 2, RoundingMode.HALF_UP) : null;
        return new TrainingLoad(acuteDaily, chronicDaily, ratio, enough, withoutEffort);
    }
}
