package org.dual.resurrection.intake.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalTime;
import org.dual.resurrection.intake.domain.DayParts;
import org.dual.resurrection.intake.port.in.IDayParts;
import org.dual.resurrection.intake.port.out.IDayPartsStore;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** {@code app.day-parts.*} si lega ai valori dichiarati; una configurazione incoerente o incompleta fa fallire l'avvio. Senza Docker. */
class DayPartsServiceTest {

    private static final String[] STANDARD = {"app.day-parts.morning.from=06:00", "app.day-parts.morning.at=08:00", "app.day-parts.lunch.from=11:00", "app.day-parts.lunch.at=13:00",
            "app.day-parts.afternoon.from=15:00", "app.day-parts.afternoon.at=17:00", "app.day-parts.evening.from=19:00", "app.day-parts.evening.at=20:00"};

    private final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(DayPartsService.class)
            .withBean(IDayPartsStore.class, () -> org.mockito.Mockito.mock(IDayPartsStore.class));

    @Test
    void bindsTheConfiguredTimes() {
        runner.withPropertyValues(STANDARD).run(context -> {
            DayParts parts = context.getBean(IDayParts.class).current();
            assertThat(parts).isEqualTo(DayParts.standard());
        });
    }

    @Test
    void customTimesMoveTheBands() {
        runner.withPropertyValues(STANDARD).withPropertyValues("app.day-parts.lunch.from=12:30", "app.day-parts.lunch.at=13:00", "app.day-parts.afternoon.from=16:00").run(context -> {
            DayParts parts = context.getBean(IDayParts.class).current();
            assertThat(parts.partOf(LocalTime.of(11, 30))).isEqualTo("morning");
            assertThat(parts.partOf(LocalTime.of(15, 30))).isEqualTo("lunch");
            assertThat(parts.partOf(LocalTime.of(16, 0))).isEqualTo("afternoon");
        });
    }

    @Test
    void incoherentTimesFailTheStartup() {
        runner.withPropertyValues(STANDARD).withPropertyValues("app.day-parts.lunch.from=16:00").run(context -> assertThat(context).hasFailed());
    }

    @Test
    void aMissingPartFailsTheStartup() {
        runner.withPropertyValues("app.day-parts.morning.from=06:00", "app.day-parts.morning.at=08:00").run(context -> assertThat(context).hasFailed());
    }
}
