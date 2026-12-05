package org.dual.resurrection.intake.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Month;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.TemporalAdjusters;
import org.dual.resurrection.food.domain.Food;
import org.dual.resurrection.food.domain.FoodDraft;
import org.dual.resurrection.food.domain.FoodSource;
import org.dual.resurrection.food.domain.FoodUnit;
import org.dual.resurrection.food.domain.Nutrients;
import org.dual.resurrection.food.port.in.IFoods;
import org.dual.resurrection.intake.domain.IntakeSource;
import org.dual.resurrection.intake.port.in.IIntakeAnalysis;
import org.dual.resurrection.intake.port.in.IIntakeLog;
import org.dual.resurrection.intake.port.in.IUserZone;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Nel database ci sono solo istanti: il giorno lo decide la query nel fuso dell'utente (finestre di istanti e {@code AT TIME ZONE}). Su un database vero.
 */
@SpringBootTest
@Transactional
class IntakeTimeZoneTest {

    private static final ZoneId ROME = ZoneId.of("Europe/Rome");
    private static final ZoneId LOS_ANGELES = ZoneId.of("America/Los_Angeles");

    @Autowired
    private IFoods foods;
    @Autowired
    private IIntakeLog intake;
    @Autowired
    private IIntakeAnalysis analysis;
    @Autowired
    private IUserZone userZone;

    @AfterEach
    void restoreTheZone() {
        userZone.useBrowser();
        userZone.remember(ZoneId.systemDefault().getId());
    }

    private Food food() {
        return foods.save(new FoodDraft(null, "Pane fuso", FoodUnit.G, new Nutrients(new BigDecimal("100"), BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE,
                BigDecimal.ZERO), FoodSource.MANUAL, null));
    }

    @Test
    void theSameInstantIsInDifferentDaysForDifferentZones() {
        Food food = food();
        LocalDate base = LocalDate.now(ZoneOffset.UTC).minusDays(10);
        // 23:30 UTC: a Roma e' gia' il giorno dopo (00:30 o 01:30), a Los Angeles e' ancora il pomeriggio dello stesso giorno
        intake.logFood(food.getId(), new BigDecimal("100"), base.atTime(23, 30).toInstant(ZoneOffset.UTC), IntakeSource.UI);

        userZone.remember(ROME.getId());
        assertThat(intake.day(base)).isEmpty();
        assertThat(intake.day(base.plusDays(1))).hasSize(1);
        assertThat(intake.totals(base.plusDays(1)).entries()).isEqualTo(1);
        assertThat(analysis.entries(base, base.plusDays(1))).hasSize(1);
        assertThat(analysis.entries(base, base.plusDays(1)).get(0).dateIn(userZone.zone())).isEqualTo(base.plusDays(1));
        assertThat(analysis.analyze(base, base.plusDays(1)).days()).extracting(d -> d.entries()).containsExactly(0, 1);

        userZone.remember(LOS_ANGELES.getId());
        assertThat(intake.day(base)).hasSize(1);
        assertThat(intake.day(base.plusDays(1))).isEmpty();
        assertThat(analysis.analyze(base, base.plusDays(1)).days()).extracting(d -> d.entries()).containsExactly(1, 0);
    }

    @Test
    void theChosenZoneBeatsTheBrowserOne() {
        Food food = food();
        LocalDate base = LocalDate.now(ZoneOffset.UTC).minusDays(10);
        intake.logFood(food.getId(), new BigDecimal("100"), base.atTime(23, 30).toInstant(ZoneOffset.UTC), IntakeSource.UI);
        userZone.remember(LOS_ANGELES.getId());

        assertThat(userZone.configure(ROME.getId())).isTrue();

        assertThat(userZone.zone()).isEqualTo(ROME);
        assertThat(intake.day(base.plusDays(1))).hasSize(1);
        userZone.useBrowser();
        assertThat(userZone.zone()).isEqualTo(LOS_ANGELES);
        assertThat(intake.day(base)).hasSize(1);
    }

    @Test
    void aDayOfTwentyThreeHoursGroupsCorrectly() {
        Food food = food();
        // l'ultima domenica di marzo dell'anno scorso: a Roma il giorno dura 23 ore (00:00+01:00 .. 00:00+02:00 del giorno dopo)
        LocalDate change = LocalDate.of(LocalDate.now(ZoneOffset.UTC).getYear() - 1, Month.MARCH, 1).with(TemporalAdjusters.lastInMonth(DayOfWeek.SUNDAY));
        Instant lastMinuteOfTheDay = change.plusDays(1).atStartOfDay(ROME).toInstant().minusSeconds(60);
        Instant firstMinuteOfTheNext = change.plusDays(1).atStartOfDay(ROME).toInstant();
        Instant firstMinuteOfTheDay = change.atStartOfDay(ROME).toInstant();
        intake.logFood(food.getId(), new BigDecimal("100"), firstMinuteOfTheDay, IntakeSource.UI);
        intake.logFood(food.getId(), new BigDecimal("100"), lastMinuteOfTheDay, IntakeSource.UI);
        intake.logFood(food.getId(), new BigDecimal("100"), firstMinuteOfTheNext, IntakeSource.UI);
        userZone.remember(ROME.getId());

        assertThat(intake.day(change)).hasSize(2);
        assertThat(intake.day(change.plusDays(1))).hasSize(1);
        assertThat(analysis.analyze(change.minusDays(1), change.plusDays(1)).days()).extracting(d -> d.entries()).containsExactly(0, 2, 1);
        assertThat(analysis.analyze(change.minusDays(1), change.plusDays(1)).daysLogged()).isEqualTo(2);
    }
}
