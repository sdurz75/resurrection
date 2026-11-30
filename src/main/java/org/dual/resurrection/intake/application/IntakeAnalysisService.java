package org.dual.resurrection.intake.application;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.dual.resurrection.food.domain.Nutrients;
import org.dual.resurrection.intake.domain.DayTotals;
import org.dual.resurrection.intake.domain.EnergySplit;
import org.dual.resurrection.intake.domain.Intake;
import org.dual.resurrection.intake.domain.IntakeRejectedException;
import org.dual.resurrection.intake.domain.WindowAnalysis;
import org.dual.resurrection.intake.port.in.IIntakeAnalysis;
import org.dual.resurrection.intake.port.out.IIntakeStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class IntakeAnalysisService implements IIntakeAnalysis {

    private static final int TOP_FOODS = 10;

    private final IIntakeStore store;
    private final Clock clock;

    @Autowired
    public IntakeAnalysisService(IIntakeStore store) {
        this(store, Clock.systemDefaultZone());
    }

    IntakeAnalysisService(IIntakeStore store, Clock clock) {
        this.store = store;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Intake> entries(LocalDate from, LocalDate to) {
        checkWindow(from, to);
        return store.findBetween(from, to);
    }

    @Override
    @Transactional(readOnly = true)
    public WindowAnalysis analyze(LocalDate from, LocalDate to) {
        checkWindow(from, to);
        LocalDate today = LocalDate.now(clock);
        Map<LocalDate, DayTotals> logged = new HashMap<>();
        for (DayTotals day : store.totalsByDay(from, to)) {
            logged.put(day.date(), day);
        }
        List<DayTotals> days = new ArrayList<>();
        Nutrients total = Nutrients.ZERO;
        Nutrients averageSum = Nutrients.ZERO;
        int averageDays = 0;
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            DayTotals day = logged.getOrDefault(d, new DayTotals(d, Nutrients.ZERO, 0));
            days.add(day);
            total = total.plus(day.total());
            if (day.entries() > 0 && !d.equals(today)) {
                averageSum = averageSum.plus(day.total());
                averageDays++;
            }
        }
        boolean todayPartial = !to.isBefore(today);
        // Se l'unico giorno registrato e' oggi, la media e' quella di oggi (parziale: lo dice todayPartial).
        if (averageDays == 0 && todayPartial && logged.containsKey(today)) {
            averageSum = logged.get(today).total();
            averageDays = 1;
        }
        Nutrients average = averageDays == 0 ? null : divide(averageSum, averageDays);
        return new WindowAnalysis(from, to, List.copyOf(days), logged.size(), total, average, averageDays, todayPartial, EnergySplit.of(total),
                store.topFoods(from, to, TOP_FOODS));
    }

    @Override
    @Transactional(readOnly = true)
    public WindowAnalysis lastDays(int days) {
        int n = Math.max(1, Math.min(days, MAX_DAYS));
        LocalDate today = LocalDate.now(clock);
        return analyze(today.minusDays(n - 1L), today);
    }

    @Override
    @Transactional(readOnly = true)
    public int currentStreak() {
        LocalDate today = LocalDate.now(clock);
        List<LocalDate> loggedDays = store.loggedDaysSince(today.minusDays(MAX_DAYS));
        if (loggedDays.isEmpty()) {
            return 0;
        }
        LocalDate expected = loggedDays.get(0).equals(today) ? today : today.minusDays(1);
        int streak = 0;
        for (LocalDate day : loggedDays) {
            if (!day.equals(expected)) {
                break;
            }
            streak++;
            expected = expected.minusDays(1);
        }
        return streak;
    }

    private void checkWindow(LocalDate from, LocalDate to) {
        if (from == null || to == null || from.isAfter(to) || to.isAfter(LocalDate.now(clock)) || ChronoUnit.DAYS.between(from, to) + 1 > MAX_DAYS) {
            throw new IntakeRejectedException("intake.error.window");
        }
    }

    private static Nutrients divide(Nutrients n, int days) {
        BigDecimal d = BigDecimal.valueOf(days);
        return new Nutrients(n.kcal().divide(d, 2, RoundingMode.HALF_UP), n.protein().divide(d, 2, RoundingMode.HALF_UP),
                n.carbs().divide(d, 2, RoundingMode.HALF_UP), n.fat().divide(d, 2, RoundingMode.HALF_UP), n.satFat().divide(d, 2, RoundingMode.HALF_UP),
                n.fiber() == null ? null : n.fiber().divide(d, 2, RoundingMode.HALF_UP));
    }
}
