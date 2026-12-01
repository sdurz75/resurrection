package org.dual.resurrection.goal.application;

import java.math.BigDecimal;
import org.dual.resurrection.goal.domain.Goal;
import org.dual.resurrection.goal.domain.GoalRejectedException;
import org.dual.resurrection.goal.domain.GoalTargets;
import org.dual.resurrection.goal.port.in.IGoals;
import org.dual.resurrection.goal.port.out.IGoalStore;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GoalService implements IGoals {

    private static final BigDecimal MAX_KCAL = new BigDecimal("10000");
    private static final BigDecimal MAX_GRAMS = new BigDecimal("1000");

    private final IGoalStore store;

    public GoalService(IGoalStore store) {
        this.store = store;
    }

    @Override
    @Transactional(readOnly = true)
    public GoalTargets current() {
        return store.findMine().map(Goal::targets).orElse(GoalTargets.NONE);
    }

    @Override
    @Transactional
    public GoalTargets save(GoalTargets targets) {
        check(targets.kcal(), MAX_KCAL);
        check(targets.protein(), MAX_GRAMS);
        check(targets.carbs(), MAX_GRAMS);
        check(targets.fat(), MAX_GRAMS);
        check(targets.satFatMax(), MAX_GRAMS);
        check(targets.fiber(), MAX_GRAMS);
        Goal goal = store.findMine().orElseGet(store::newForMe);
        goal.update(targets);
        return store.save(goal).targets();
    }

    private static void check(BigDecimal value, BigDecimal max) {
        if (value != null && (value.signum() <= 0 || value.compareTo(max) > 0)) {
            throw new GoalRejectedException("goal.error.range");
        }
    }
}
