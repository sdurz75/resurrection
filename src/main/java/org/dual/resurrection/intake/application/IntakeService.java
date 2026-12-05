package org.dual.resurrection.intake.application;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import com.trenolab.hexa.core.authz.port.in.IDataScope;
import org.dual.resurrection.food.domain.Food;
import org.dual.resurrection.food.domain.FoodUnit;
import org.dual.resurrection.food.domain.Nutrients;
import org.dual.resurrection.food.port.in.IFoods;
import org.dual.resurrection.intake.domain.DayTotals;
import org.dual.resurrection.intake.domain.Days;
import org.dual.resurrection.intake.domain.Intake;
import org.dual.resurrection.intake.domain.IntakeRejectedException;
import org.dual.resurrection.intake.domain.IntakeSource;
import org.dual.resurrection.intake.domain.RecalcPreview;
import org.dual.resurrection.intake.port.in.IIntakeLog;
import org.dual.resurrection.intake.port.in.IUserZone;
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
    private final IUserZone zone;
    private final Clock clock;

    @Autowired
    public IntakeService(IIntakeStore store, IFoods foods, IMeals meals, IDataScope scope, IUserZone zone) {
        this(store, foods, meals, scope, zone, Clock.systemUTC());
    }

    /** {@code clock} dice solo QUANDO e' adesso (un istante); il giorno lo decide il fuso dell'utente ({@code zone}). */
    IntakeService(IIntakeStore store, IFoods foods, IMeals meals, IDataScope scope, IUserZone zone, Clock clock) {
        this.store = store;
        this.foods = foods;
        this.meals = meals;
        this.scope = scope;
        this.zone = zone;
        this.clock = clock;
    }

    @Override
    @Transactional
    public Intake logFood(long foodId, BigDecimal quantity, Instant eatenAt, IntakeSource source) {
        return logFood(foodId, quantity, null, eatenAt, source);
    }

    @Override
    @Transactional
    public Intake logFood(long foodId, BigDecimal quantity, String mealName, Instant eatenAt, IntakeSource source) {
        checkQuantity(quantity);
        String meal = mealName == null || mealName.isBlank() ? null : mealName.strip().substring(0, Math.min(mealName.strip().length(), 120));
        Food food = foods.find(foodId).orElseThrow(() -> new IntakeRejectedException("intake.error.foodNotFound"));
        Instant at = eatenAt == null ? clock.instant() : eatenAt;
        return store.save(new Intake(scope.ownerKey(), at, food.getId(), food.getName(), null, meal, quantity, food.getUnit(),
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
        return store.save(new Intake(scope.ownerKey(), at, null, trimmed, null, meal, quantity, unit, per100.forQuantity(quantity), source));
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
        List<Intake> saved = new ArrayList<>();
        for (MealLine line : detail.lines()) {
            BigDecimal quantity = line.item().getQuantity().multiply(multiplier).setScale(2, RoundingMode.HALF_UP);
            Food food = line.food();
            saved.add(store.save(new Intake(scope.ownerKey(), at, food.getId(), food.getName(), detail.meal().getId(), detail.meal().getName(),
                    quantity, food.getUnit(), food.forQuantity(quantity), source)));
        }
        return saved;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Intake> find(long intakeId) {
        return store.findById(intakeId);
    }

    @Override
    @Transactional
    public Intake changeQuantity(long intakeId, BigDecimal quantity) {
        checkQuantity(quantity);
        Intake entry = store.findById(intakeId).orElseThrow(() -> new IntakeRejectedException("intake.error.entryNotFound"));
        Food food = entry.getFoodId() == null ? null : foods.find(entry.getFoodId()).filter(f -> f.getUnit() == entry.getUnit()).orElse(null);
        // Il cibo c'e' ancora: i valori attuali. Altrimenti (cibo cancellato o stima da foto) si scalano quelli registrati: il codice, mai il modello.
        Nutrients fresh = food != null ? food.forQuantity(quantity) : entry.nutrients().per100From(entry.getQuantity()).forQuantity(quantity);
        entry.changeQuantity(quantity, fresh);
        return store.save(entry);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Intake> day(LocalDate date) {
        return store.findBetween(Days.start(date, zone.zone()), Days.end(date, zone.zone()));
    }

    @Override
    @Transactional(readOnly = true)
    public DayTotals totals(LocalDate date) {
        List<Intake> entries = day(date);
        Nutrients total = Nutrients.ZERO;
        for (Intake entry : entries) {
            total = total.plus(entry.nutrients());
        }
        return new DayTotals(date, total, entries.size());
    }

    @Override
    public LocalDate today() {
        return LocalDate.now(clock.withZone(zone.zone()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Intake> recentFoodEntries(int limit) {
        return store.recentFoodEntries(limit);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Long> recentMealIds(int limit) {
        return store.recentMealIds(limit);
    }

    @Override
    @Transactional
    public void delete(long intakeId) {
        store.findById(intakeId).ifPresent(entry -> {
            if (entry.getMealName() == null) {
                store.delete(entry);
                return;
            }
            // un pasto si elimina per intero: tutte le voci con lo stesso nome e lo stesso orario
            store.findBetween(entry.getEatenAt(), entry.getEatenAt().plus(1, java.time.temporal.ChronoUnit.MICROS)).stream()
                    .filter(e -> entry.getMealName().equals(e.getMealName()) && entry.getEatenAt().equals(e.getEatenAt()))
                    .forEach(store::delete);
        });
    }

    @Override
    @Transactional(readOnly = true)
    public RecalcPreview previewRecalculation(long foodId, LocalDate from, LocalDate to) {
        return recalc(foodId, from, to, false);
    }

    @Override
    @Transactional
    public RecalcPreview recalculate(long foodId, LocalDate from, LocalDate to) {
        return recalc(foodId, from, to, true);
    }

    /** Un solo criterio per anteprima e applicazione, cosi' il numero mostrato e' quello che poi si scrive. */
    private RecalcPreview recalc(long foodId, LocalDate from, LocalDate to, boolean apply) {
        if (from == null || to == null) {
            throw new IntakeRejectedException("intake.error.recalcDate");
        }
        if (to.isBefore(from)) {
            throw new IntakeRejectedException("intake.error.recalcPeriod");
        }
        Food food = foods.find(foodId).orElseThrow(() -> new IntakeRejectedException("intake.error.foodNotFound"));
        int changed = 0;
        int unchanged = 0;
        int skipped = 0;
        Nutrients delta = Nutrients.ZERO;
        for (Intake entry : store.findByFoodBetween(foodId, Days.start(from, zone.zone()), Days.end(to, zone.zone()))) {
            if (entry.getUnit() != food.getUnit()) {
                skipped++;
                continue;
            }
            Nutrients fresh = food.forQuantity(entry.getQuantity());
            Nutrients old = entry.nutrients();
            if (same(fresh, old)) {
                unchanged++;
                continue;
            }
            changed++;
            delta = delta.plus(fresh.minus(old));
            if (apply) {
                entry.recalculate(fresh);
                store.save(entry);
            }
        }
        return new RecalcPreview(changed, unchanged, skipped, delta);
    }

    private static boolean same(Nutrients a, Nutrients b) {
        boolean fiber = a.fiber() == null ? b.fiber() == null : b.fiber() != null && a.fiber().compareTo(b.fiber()) == 0;
        return fiber && a.kcal().compareTo(b.kcal()) == 0 && a.protein().compareTo(b.protein()) == 0 && a.carbs().compareTo(b.carbs()) == 0
                && a.fat().compareTo(b.fat()) == 0 && a.satFat().compareTo(b.satFat()) == 0;
    }

    private static void checkQuantity(BigDecimal quantity) {
        if (quantity == null || quantity.signum() <= 0 || quantity.compareTo(MAX_QUANTITY) > 0) {
            throw new IntakeRejectedException("intake.error.quantity");
        }
    }
}
