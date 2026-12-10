package org.dual.resurrection.health.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.dual.resurrection.food.domain.Nutrients;
import org.dual.resurrection.health.domain.CalibrationParams;
import org.dual.resurrection.health.domain.DayValues;
import org.dual.resurrection.health.domain.HealthDay;
import org.dual.resurrection.health.domain.WeightEnergyLink;
import org.dual.resurrection.health.port.out.IHealthStore;
import org.dual.resurrection.intake.domain.DayTotals;
import org.dual.resurrection.intake.domain.IntakeRejectedException;
import org.dual.resurrection.intake.domain.WindowAnalysis;
import org.dual.resurrection.intake.port.in.IIntakeAnalysis;
import org.dual.resurrection.intake.port.in.IIntakeDayFlags;
import org.dual.resurrection.intake.port.in.IUserZone;
import org.junit.jupiter.api.Test;

/** Il servizio senza Spring, con porte finte: quali giorni passa al calcolo (mai oggi, mai i giorni incompleti) e che consumo usa. */
class WeightEnergyServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 9);

    private final IHealthStore health = mock(IHealthStore.class);
    private final IIntakeAnalysis intake = mock(IIntakeAnalysis.class);
    private final IIntakeDayFlags flags = mock(IIntakeDayFlags.class);
    private final IUserZone zone = mock(IUserZone.class);
    private final WeightEnergyService service = new WeightEnergyService(health, intake, flags, zone, CalibrationParams.DEFAULTS,
            Clock.fixed(Instant.parse("2026-12-09T10:00:00Z"), ZoneOffset.UTC));

    WeightEnergyServiceTest() {
        when(zone.zone()).thenReturn(ZoneId.of("Europe/Rome"));
        when(flags.incomplete(any(), any())).thenReturn(Set.of());
        when(health.days(any(), any())).thenReturn(List.of());
    }

    private static DayTotals eaten(LocalDate date, String kcal) {
        return new DayTotals(date, new Nutrients(new BigDecimal(kcal), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO), 2);
    }

    private static HealthDay watch(LocalDate date, String active, String basal, String weight) {
        HealthDay day = new HealthDay("x", date);
        day.merge(new DayValues(date, new BigDecimal(active), new BigDecimal(basal), null, weight == null ? null : new BigDecimal(weight), null));
        return day;
    }

    private void diary(List<DayTotals> days) {
        when(intake.analyze(any(), any())).thenAnswer(i -> new WindowAnalysis(i.getArgument(0), i.getArgument(1), days, days.size(), Nutrients.ZERO, null, 0,
                false, null, List.of()));
    }

    @Test
    void todayIsNeverReadAndAPeriodOfOnlyTodayHasNoCompleteDay() {
        WeightEnergyLink.Result r = service.link(TODAY, TODAY);

        assertThat(r.trendGap()).isEqualTo(WeightEnergyLink.Gap.NO_COMPLETE_DAYS);
        verify(intake, never()).analyze(any(), any());
    }

    @Test
    void thePeriodEndsYesterdayWhenItReachesToday() {
        diary(List.of());

        WeightEnergyLink.Result r = service.link(TODAY.minusDays(20), TODAY);

        assertThat(r.to()).isEqualTo(TODAY.minusDays(1));
        verify(intake).analyze(TODAY.minusDays(20), TODAY.minusDays(1));
    }

    @Test
    void aStartAfterTheEndIsLeftToTheDiaryToRefuse() {
        when(intake.analyze(any(), any())).thenThrow(new IntakeRejectedException("intake.error.period"));

        assertThatThrownBy(() -> service.link(TODAY.minusDays(1), TODAY.minusDays(5))).isInstanceOf(IntakeRejectedException.class);
    }

    @Test
    void daysMarkedIncompleteAreNotCountedAsEatenAndTheBurnIsTheRawOne() {
        List<DayTotals> days = new ArrayList<>();
        List<HealthDay> healthDays = new ArrayList<>();
        for (int i = 20; i >= 1; i--) {
            LocalDate d = TODAY.minusDays(i);
            days.add(eaten(d, "2000"));
            healthDays.add(watch(d, "500", "1800", "80"));
        }
        diary(days);
        when(health.days(any(), any())).thenReturn(healthDays);
        when(flags.incomplete(any(), any())).thenReturn(Set.of(TODAY.minusDays(1), TODAY.minusDays(2)));

        WeightEnergyLink.Result r = service.link(TODAY.minusDays(20), TODAY.minusDays(1));

        assertThat(r.loggedDays()).isEqualTo(18);
        assertThat(r.meanIntake()).isEqualTo(2000.0);
        assertThat(r.balance()).isNotNull();
        // consumo grezzo: 500 + 1800, senza nessun fattore
        assertThat(r.balance().meanBurn()).isEqualTo(2300.0);
        assertThat(r.balance().recorded()).isEqualTo(-300.0);
        assertThat(r.balance().days()).isEqualTo(18);
    }
}
