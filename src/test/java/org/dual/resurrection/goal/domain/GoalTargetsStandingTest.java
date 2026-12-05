package org.dual.resurrection.goal.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class GoalTargetsStandingTest {

    /** 2000 kcal: tetto dei saturi 22,2 g (10% a 9 kcal al grammo). */
    private final GoalTargets targets = new GoalTargets(new BigDecimal("2000"), null, null);

    private static BigDecimal g(String v) {
        return new BigDecimal(v);
    }

    @Test
    void satFatIsRedOverTheCapYellowFromNinetyPercentBlackBelow() {
        assertThat(targets.satFatStanding(g("22.3")).tone()).isEqualTo("danger");
        assertThat(targets.satFatStanding(g("22.2")).tone()).isEqualTo("warning");
        assertThat(targets.satFatStanding(g("19.98")).tone()).isEqualTo("warning");
        assertThat(targets.satFatStanding(g("19.9")).tone()).isEqualTo("default");
        assertThat(targets.satFatStanding(g("0")).tone()).isEqualTo("default");
    }

    @Test
    void satFatHasNoSignalWithoutValueOrCap() {
        assertThat(targets.satFatStanding(null)).isEqualTo(Standing.OK);
        assertThat(GoalTargets.NONE.satFatStanding(g("50"))).isEqualTo(Standing.OK);
    }

    @Test
    void fiberIsNeverExceededAndYellowBelowNinetyPercent() {
        assertThat(targets.fiberStanding(g("22.4")).tone()).isEqualTo("warning");
        assertThat(targets.fiberStanding(g("22.5")).tone()).isEqualTo("default");
        assertThat(targets.fiberStanding(g("80")).tone()).isEqualTo("default");
        assertThat(targets.fiberStanding(null)).isEqualTo(Standing.OK);
    }
}
