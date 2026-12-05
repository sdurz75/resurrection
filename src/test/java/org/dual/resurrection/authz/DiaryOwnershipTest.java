package org.dual.resurrection.authz;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;
import com.trenolab.hexa.core.authz.domain.MultiUserEnabledEvent;
import com.trenolab.hexa.core.authz.domain.UserDeletedEvent;
import com.trenolab.hexa.core.authz.port.in.IDataScope;
import org.dual.resurrection.food.domain.Food;
import org.dual.resurrection.food.domain.FoodDraft;
import org.dual.resurrection.food.domain.FoodSource;
import org.dual.resurrection.food.domain.FoodUnit;
import org.dual.resurrection.food.domain.Nutrients;
import org.dual.resurrection.food.port.in.IFoods;
import org.dual.resurrection.goal.domain.GoalTargets;
import org.dual.resurrection.goal.port.in.IGoals;
import org.dual.resurrection.intake.domain.DayParts;
import org.dual.resurrection.intake.domain.IntakeSource;
import org.dual.resurrection.intake.port.in.IDayParts;
import org.dual.resurrection.intake.port.in.IIntakeAnalysis;
import org.dual.resurrection.intake.port.in.IIntakeLog;
import org.dual.resurrection.meal.domain.Meal;
import org.dual.resurrection.meal.port.in.IMeals;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

/**
 * Il diario e' personale anche per chi vede tutto (amministratore, {@code data:all}: {@code restrictedTo()} vuoto); e segue la vita degli utenti: accesa la
 * multiutenza le righe {@code local} passano all'amministratore, un utente cancellato porta via le sue.
 */
@SpringBootTest
@Transactional
class DiaryOwnershipTest {

    @MockitoBean
    private IDataScope scope;

    @Autowired
    private IFoods foods;

    @Autowired
    private IMeals meals;

    @Autowired
    private IIntakeLog intake;

    @Autowired
    private IIntakeAnalysis analysis;

    @Autowired
    private IGoals goals;

    @Autowired
    private IDayParts dayParts;

    @Autowired
    private ApplicationEventPublisher events;

    private void actAs(String owner, boolean seesEverything) {
        when(scope.ownerKey()).thenReturn(owner);
        when(scope.restrictedTo()).thenReturn(seesEverything ? Optional.empty() : Optional.of(owner));
    }

    private Food diary(String foodName) {
        Food food = foods.save(new FoodDraft(null, foodName, FoodUnit.G, new Nutrients(new BigDecimal("100"), BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE,
                BigDecimal.ZERO), FoodSource.MANUAL, null));
        Meal meal = meals.create("Pranzo " + foodName);
        meals.addItem(meal.getId(), food.getId(), BigDecimal.TEN);
        intake.logFood(food.getId(), new BigDecimal("100"), null, IntakeSource.UI);
        goals.save(new GoalTargets(new BigDecimal("1800"), null, null));
        dayParts.save(new DayParts(java.util.List.of(new DayParts.Part(DayParts.MORNING, java.time.LocalTime.of(5, 0), java.time.LocalTime.of(8, 0)),
                new DayParts.Part(DayParts.LUNCH, java.time.LocalTime.of(12, 0), java.time.LocalTime.of(13, 0)),
                new DayParts.Part(DayParts.AFTERNOON, java.time.LocalTime.of(15, 0), java.time.LocalTime.of(17, 0)),
                new DayParts.Part(DayParts.EVENING, java.time.LocalTime.of(19, 0), java.time.LocalTime.of(20, 0)))));
        return food;
    }

    @Test
    void theAdministratorSeesOnlyTheirOwnDiary() {
        actAs("bob", false);
        diary("Mela");

        actAs("admin", true);
        assertThat(intake.day(intake.today())).isEmpty();
        assertThat(analysis.lastDays(7).daysLogged()).isZero();
        assertThat(foods.search("", 50)).isEmpty();
        assertThat(meals.list()).isEmpty();
        assertThat(goals.current().isEmpty()).isTrue();
        assertThat(dayParts.isCustomized()).isFalse();

        goals.save(new GoalTargets(new BigDecimal("2500"), null, null));
        actAs("bob", false);
        assertThat(goals.current().kcal()).isEqualByComparingTo("1800");
        assertThat(dayParts.current().start(DayParts.LUNCH)).contains(java.time.LocalTime.of(12, 0));
    }

    @Test
    void enablingMultiUserGivesTheLocalDiaryToTheAdministrator() {
        actAs(IDataScope.LOCAL_OWNER, true);
        diary("Pera");

        events.publishEvent(new MultiUserEnabledEvent("admin-1"));

        actAs("admin-1", true);
        assertThat(intake.day(intake.today())).hasSize(1);
        assertThat(foods.search("pera", 5)).hasSize(1);
        assertThat(meals.list()).hasSize(1);
        assertThat(goals.current().kcal()).isEqualByComparingTo("1800");
        assertThat(dayParts.isCustomized()).isTrue();
    }

    @Test
    void aDeletedUserTakesTheirDiaryAway() {
        actAs("carla", false);
        diary("Kiwi");
        actAs("dario", false);
        diary("Uva");

        events.publishEvent(new UserDeletedEvent("carla"));

        actAs("carla", false);
        assertThat(foods.search("", 50)).isEmpty();
        assertThat(meals.list()).isEmpty();
        assertThat(intake.day(intake.today())).isEmpty();
        assertThat(goals.current().isEmpty()).isTrue();
        assertThat(dayParts.isCustomized()).isFalse();
        actAs("dario", false);
        assertThat(dayParts.isCustomized()).isTrue();
        assertThat(foods.search("", 50)).hasSize(1);
        assertThat(intake.day(intake.today())).hasSize(1);
    }
}
