package org.dual.resurrection.health.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.dual.resurrection.food.domain.Nutrients;
import org.dual.resurrection.health.domain.CalibrationParams;
import org.dual.resurrection.health.domain.CorrectionMode;
import org.dual.resurrection.health.domain.ExpenditureCorrection;
import org.dual.resurrection.health.domain.UserWatchCorrection;
import org.dual.resurrection.health.port.out.IHealthStore;
import org.dual.resurrection.health.port.out.IWatchCorrectionStore;
import org.dual.resurrection.intake.domain.WindowAnalysis;
import org.dual.resurrection.intake.port.in.IIntakeAnalysis;
import org.dual.resurrection.intake.port.in.IIntakeDayFlags;
import org.dual.resurrection.intake.port.in.IUserZone;
import org.junit.jupiter.api.Test;

/** Il servizio senza Spring, con porte finte: quali giorni legge, il tetto di un anno, la scelta raw/corretto. */
class WatchCalibrationServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 9);

    private final IHealthStore health = mock(IHealthStore.class);
    private final IIntakeAnalysis intake = mock(IIntakeAnalysis.class);
    private final IIntakeDayFlags flags = mock(IIntakeDayFlags.class);
    private final IUserZone zone = mock(IUserZone.class);
    private final IWatchCorrectionStore store = mock(IWatchCorrectionStore.class);
    private final WatchCalibrationService service = new WatchCalibrationService(health, intake, flags, zone, store, CalibrationParams.DEFAULTS,
            Clock.fixed(Instant.parse("2026-12-09T10:00:00Z"), ZoneOffset.UTC));

    WatchCalibrationServiceTest() {
        when(zone.zone()).thenReturn(ZoneId.of("Europe/Rome"));
        when(intake.analyze(any(), any())).thenAnswer(i -> new WindowAnalysis(i.getArgument(0), i.getArgument(1), List.of(), 0, Nutrients.ZERO, null, 0, false,
                null, List.of()));
        when(health.days(any(), any())).thenReturn(List.of());
        when(flags.incomplete(any(), any())).thenReturn(Set.of());
    }

    @Test
    void itReadsThreeWindowsBeforeTheFirstDayUpToYesterday() {
        service.calibrate(TODAY.minusDays(29), TODAY);

        verify(intake).analyze(TODAY.minusDays(29).minusDays(3L * 42), TODAY.minusDays(1));
        verify(health).days(TODAY.minusDays(29).minusDays(3L * 42), TODAY.minusDays(1));
    }

    /** Un anno al massimo, tenuto dalla fine: gli ultimi giorni di un periodo lungo hanno la loro stima, non quella di mesi prima. */
    @Test
    void neverMoreThanAYearOfDataCountedFromTheEnd() {
        service.calibrate(TODAY.minusDays(365), TODAY);

        verify(intake).analyze(TODAY.minusDays(1).minusDays(IIntakeAnalysis.MAX_DAYS - 1L), TODAY.minusDays(1));
    }

    @Test
    void aPastPeriodIsReadUpToItsLastDay() {
        service.calibrate(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31));

        verify(intake).analyze(LocalDate.of(2026, 3, 1).minusDays(3L * 42), LocalDate.of(2026, 3, 31));
    }

    @Test
    void withoutAnEstimateTheCorrectionIsRawAndRawNeverReadsAnything() {
        assertThat(service.correction(TODAY.minusDays(6), TODAY, CorrectionMode.CORRECTED)).isSameAs(ExpenditureCorrection.RAW);
        assertThat(service.correction(TODAY.minusDays(6), TODAY, CorrectionMode.RAW)).isSameAs(ExpenditureCorrection.RAW);
        verify(intake).analyze(any(), any());
    }

    @Test
    void theChoiceDefaultsToCorrectedAndTheSameChoiceWritesNothing() {
        when(store.findMine()).thenReturn(Optional.empty());
        assertThat(service.preferred()).isEqualTo(CorrectionMode.CORRECTED);

        UserWatchCorrection row = new UserWatchCorrection("local");
        row.update(CorrectionMode.RAW);
        when(store.findMine()).thenReturn(Optional.of(row));
        service.prefer(CorrectionMode.RAW);
        verify(store, never()).save(any());
        service.prefer(CorrectionMode.CORRECTED);
        verify(store).save(row);
        assertThat(row.mode()).isEqualTo(CorrectionMode.CORRECTED);
    }
}
