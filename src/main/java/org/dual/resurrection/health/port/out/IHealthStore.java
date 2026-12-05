package org.dual.resurrection.health.port.out;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.dual.resurrection.health.domain.HealthDay;
import org.dual.resurrection.health.domain.HealthWorkout;

/** Persistenza dei dati di salute della persona corrente. */
public interface IHealthStore {

    List<HealthDay> days(LocalDate from, LocalDate to);

    List<HealthDay> daysOn(Collection<LocalDate> dates);

    /** Una riga nuova marcata col proprietario corrente. */
    HealthDay newDay(LocalDate date);

    HealthDay saveDay(HealthDay day);

    /** Gli allenamenti con {@code from <= start_at < to} (finestra di istanti nel fuso dell'utente), dal piu' recente. */
    List<HealthWorkout> workouts(java.time.Instant from, java.time.Instant to);

    List<HealthWorkout> workoutsWithIds(Collection<String> externalIds);

    HealthWorkout newWorkout(String externalId);

    HealthWorkout saveWorkout(HealthWorkout workout);

    /** L'inizio del primo allenamento registrato. */
    Optional<java.time.Instant> firstWorkoutAt();

    void reassignOwner(String from, String to);

    void deleteByOwner(String owner);
}
