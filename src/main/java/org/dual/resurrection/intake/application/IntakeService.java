package org.dual.resurrection.intake.application;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import com.trenolab.hexa.core.authz.port.in.IDataScope;
import org.dual.resurrection.food.domain.Food;
import org.dual.resurrection.food.domain.FoodUnit;
import org.dual.resurrection.food.domain.Nutrients;
import org.dual.resurrection.food.port.in.IFoods;
import org.dual.resurrection.intake.domain.DayTotals;
import org.dual.resurrection.intake.domain.Intake;
import org.dual.resurrection.intake.domain.IntakeRejectedException;
import org.dual.resurrection.intake.domain.IntakeSource;
import org.dual.resurrection.intake.port.in.IIntakeLog;
import org.dual.resurrection.intake.port.out.IIntakeStore;
import org.dual.resurrection.meal.domain.MealDetail;
import org.dual.resurrection.meal.domain.MealLine;
import org.dual.resurrection.meal.port.in.IMeals;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class IntakeService implements IIntakeLog {

    private static final BigDecimal MAX_QUANTITY = new BigDecimal("100000");

    private final IIntakeStore store;
    private final IFoods foods;
    private final IMeals meals;
    private final IDataScope scope;
    private final Clock clock;

    @Autowired
    public IntakeService(IIntakeStore store, IFoods foods, IMeals meals, IDataScope scope) {
        this(store, foods, meals, scope, Clock.systemDefaultZone());
    }

    IntakeService(IIntakeStore store, IFoods foods, IMeals meals, IDataScope scope, Clock clock) {
        this.store = store;
        this.foods = foods;
        this.meals = meals;
        this.scope = scope;
        this.clock = clock;
    }

    @Override
    @Transactional
    public Intake logFood(long foodId, BigDecimal quantity, Instant eatenAt, IntakeSource source) {
        checkQuantity(quantity);
        Food food = foods.find(foodId).orElseThrow(() -> new IntakeRejectedException("intake.error.foodNotFound"));
        Instant at = eatenAt == null ? clock.instant() : eatenAt;
        return store.save(new Intake(scope.ownerKey(), at, localDate(at), food.getId(), food.getName(), null, null, quantity, food.getUnit(),
                food.forQuantity(quantity), source));
    }

    @Override
    @Transactional
    public Intake logCustom(String name, BigDecimal quantity, FoodUnit unit, Nutrients per100, String mealName, Instant eatenAt, IntakeSource source) {
        checkQuantity(quantity);
        String trimmed = name == null ? "" : name.strip();
        if (trimmed.isEmpty() || trimmed.length() > 160 || unit == null || per100 == null || per100.isInvalid()) {
            throw new IntakeRejectedException("intake.error.custom");
        }
        String meal = mealName == null || mealName.isBlank() ? null : mealName.strip().substring(0, Math.min(mealName.strip().length(), 120));
        Instant at = eatenAt == null ? clock.instant() : eatenAt;
        return store.save(new Intake(scope.ownerKey(), at, localDate(at), null, trimmed, null, meal, quantity, unit, per100.forQuantity(quantity), source));
    }

    @Override
    @Transactional
    public List<Intake> logMeal(long mealId, BigDecimal multiplier, Instant eatenAt, IntakeSource source) {
        if (multiplier == null || multiplier.signum() <= 0 || multiplier.compareTo(new BigDecimal("100")) > 0) {
            throw new IntakeRejectedException("intake.error.multiplier");
        }
        MealDetail detail = meals.detail(mealId).orElseThrow(() -> new IntakeRejectedException("intake.error.mealNotFound"));
        if (detail.lines().isEmpty()) {
            throw new IntakeRejectedException("intake.error.mealEmpty");
        }
        Instant at = eatenAt == null ? clock.instant() : eatenAt;
        LocalDate date = localDate(at);
        List<Intake> saved = new ArrayList<>();
        for (MealLine line : detail.lines()) {
            BigDecimal quantity = line.item().getQuantity().multiply(multiplier).setScale(2, RoundingMode.HALF_UP);
            Food food = line.food();
            saved.add(store.save(new Intake(scope.ownerKey(), at, date, food.getId(), food.getName(), detail.meal().getId(), detail.meal().getName(),
                    quantity, food.getUnit(), food.forQuantity(quantity), source)));
        }
        return saved;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Intake> day(LocalDate date) {
        return store.findByDate(date);
    }

    @Override
    @Transactional(readOnly = true)
    public DayTotals totals(LocalDate date) {
        List<Intake> entries = store.findByDate(date);
        Nutrients total = Nutrients.ZERO;
        for (Intake entry : entries) {
            total = total.plus(entry.nutrients());
        }
        return new DayTotals(date, total, entries.size());
    }

    @Override
    public LocalDate today() {
        return LocalDate.now(clock);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Long> recentMealIds(int limit) {
        return store.recentMealIds(limit);
    }

    @Override
    @Transactional
    public void delete(long intakeId) {
        store.findById(intakeId).ifPresent(store::delete);
    }

    private LocalDate localDate(Instant at) {
        return at.atZone(clock.getZone()).toLocalDate();
    }

    private static void checkQuantity(BigDecimal quantity) {
        if (quantity == null || quantity.signum() <= 0 || quantity.compareTo(MAX_QUANTITY) > 0) {
            throw new IntakeRejectedException("intake.error.quantity");
        }
    }
}
