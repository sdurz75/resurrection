package org.dual.resurrection.intake.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.dual.resurrection.food.domain.Nutrients;
import org.dual.resurrection.intake.domain.DayTotals;
import org.dual.resurrection.intake.domain.Days;
import org.dual.resurrection.intake.domain.FoodShare;
import org.dual.resurrection.intake.domain.Intake;
import org.dual.resurrection.intake.domain.IntakeRejectedException;
import org.dual.resurrection.intake.domain.WindowAnalysis;
import org.dual.resurrection.intake.port.in.IUserZone;
import org.dual.resurrection.intake.port.out.IIntakeStore;
import org.junit.jupiter.api.Test;

/** L'analisi senza database: uno store finto con i totali per giorno e un orologio fisso. */
class IntakeAnalysisServiceTest {

    private static final ZoneId ROME = ZoneId.of("Europe/Rome");
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 26);

    private final List<DayTotals> logged = new ArrayList<>();

    private final IIntakeStore store = new IIntakeStore() {
        @Override
        public List<DayTotals> totalsByDay(Instant from, Instant to, ZoneId zone) {
            return logged.stream().filter(d -> !Days.start(d.date(), zone).isBefore(from) && Days.start(d.date(), zone).isBefore(to)).toList();
        }

        @Override
        public List<FoodShare> topFoods(Instant from, Instant to, int limit) {
            return List.of();
        }

        @Override
        public List<org.dual.resurrection.intake.domain.Intake> recentFoodEntries(int limit) {
            return List.of();
        }

        @Override
        public List<Long> recentMealIds(int limit) {
            return List.of();
        }

        @Override
        public List<LocalDate> loggedDaysSince(Instant from, ZoneId zone) {
            return logged.stream().map(DayTotals::date).filter(d -> !Days.start(d, zone).isBefore(from)).sorted((a, b) -> b.compareTo(a)).toList();
        }

        @Override
        public Intake save(Intake intake) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<Intake> findBetween(Instant from, Instant to) {
            return List.of();
        }

        @Override
        public List<Intake> findByFoodBetween(long foodId, Instant from, Instant to) {
            return List.of();
        }

        @Override
        public Optional<Intake> findById(long id) {
            return Optional.empty();
        }

        @Override
        public void delete(Intake intake) {
        }

        @Override
        public void reassignOwner(String from, String to) {
        }

        @Override
        public void deleteByOwner(String owner) {
        }
    };

    private final IUserZone userZone = mock(IUserZone.class);
    private final IntakeAnalysisService service;

    IntakeAnalysisServiceTest() {
        when(userZone.zone()).thenReturn(ROME);
        service = new IntakeAnalysisService(store, userZone, Clock.fixed(TODAY.atTime(15, 0).atZone(ROME).toInstant(), ROME));
    }

    private void log(LocalDate day, String kcal, String protein, String carbs, String fat, String satFat) {
        logged.add(new DayTotals(day, new Nutrients(new BigDecimal(kcal), new BigDecimal(protein), new BigDecimal(carbs), new BigDecimal(fat),
                new BigDecimal(satFat)), 3));
    }

    @Test
    void everyDayOfTheWindowIsThereAndUnloggedDaysAreNotZeroDays() {
        log(TODAY.minusDays(6), "2000", "100", "250", "60", "20");
        log(TODAY.minusDays(3), "1800", "80", "200", "70", "25");

        WindowAnalysis a = service.lastDays(7);

        assertThat(a.days()).hasSize(7);
        assertThat(a.days().get(0).date()).isEqualTo(TODAY.minusDays(6));
        assertThat(a.days().get(1).entries()).isZero();
        assertThat(a.daysLogged()).isEqualTo(2);
        // media per giorno REGISTRATO, non per giorno di calendario
        assertThat(a.average().kcal()).isEqualByComparingTo("1900");
        assertThat(a.averageDays()).isEqualTo(2);
    }

    @Test
    void todayIsLeftOutOfTheAverageWhileItIsInProgress() {
        log(TODAY.minusDays(1), "2000", "100", "250", "60", "20");
        log(TODAY, "300", "10", "40", "10", "3");

        WindowAnalysis a = service.lastDays(7);

        assertThat(a.average().kcal()).isEqualByComparingTo("2000");
        assertThat(a.todayPartial()).isTrue();
        assertThat(a.total().kcal()).isEqualByComparingTo("2300");
    }

    @Test
    void withOnlyTodayLoggedTheAverageIsTodayMarkedPartial() {
        log(TODAY, "300", "10", "40", "10", "3");

        WindowAnalysis a = service.lastDays(7);

        assertThat(a.average().kcal()).isEqualByComparingTo("300");
        assertThat(a.averageDays()).isEqualTo(1);
        assertThat(a.todayPartial()).isTrue();
    }

    @Test
    void theEnergySplitAddsUpToAHundred() {
        log(TODAY.minusDays(1), "2000", "100", "250", "60", "20");

        WindowAnalysis a = service.lastDays(7);

        // 400 + 1000 + 540 kcal = 1940: 21% + 52% + 27%; saturi 180/1940 = 9%
        assertThat(a.split().proteinPct().add(a.split().carbsPct()).add(a.split().fatPct())).isEqualByComparingTo("100");
        assertThat(a.split().proteinPct()).isEqualByComparingTo("21");
        assertThat(a.split().satFatPct()).isEqualByComparingTo("9");
    }

    @Test
    void theStreakDoesNotBreakInTheMorning() {
        log(TODAY.minusDays(1), "2000", "1", "1", "1", "1");
        log(TODAY.minusDays(2), "2000", "1", "1", "1", "1");
        log(TODAY.minusDays(4), "2000", "1", "1", "1", "1");

        assertThat(service.currentStreak()).isEqualTo(2);

        log(TODAY, "100", "1", "1", "1", "1");
        assertThat(service.currentStreak()).isEqualTo(3);
    }

    @Test
    void anEmptyDiaryHasNoAverageAndNoStreak() {
        WindowAnalysis a = service.lastDays(30);

        assertThat(a.average()).isNull();
        assertThat(a.split().isEmpty()).isTrue();
        assertThat(service.currentStreak()).isZero();
    }

    @Test
    void invalidWindowsAreRefused() {
        assertThatThrownBy(() -> service.analyze(TODAY, TODAY.minusDays(1))).isInstanceOf(IntakeRejectedException.class);
        assertThatThrownBy(() -> service.analyze(TODAY, TODAY.plusDays(1))).isInstanceOf(IntakeRejectedException.class);
        assertThatThrownBy(() -> service.analyze(TODAY.minusDays(366), TODAY)).isInstanceOf(IntakeRejectedException.class);
        assertThat(service.analyze(TODAY.minusDays(365), TODAY).days()).hasSize(366);
    }
}
