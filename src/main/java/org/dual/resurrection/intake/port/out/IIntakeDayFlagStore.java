package org.dual.resurrection.intake.port.out;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.dual.resurrection.intake.domain.IntakeDayFlag;

/** Persistenza dei giorni segnati incompleti dalla persona corrente. */
public interface IIntakeDayFlagStore {

    Optional<IntakeDayFlag> findMine(LocalDate date);

    /** I segni della persona corrente fra {@code from} e {@code to} (compresi). */
    List<IntakeDayFlag> mine(LocalDate from, LocalDate to);

    /** Una riga nuova marcata col proprietario corrente. */
    IntakeDayFlag newForMe(LocalDate date);

    IntakeDayFlag save(IntakeDayFlag flag);

    void reassignOwner(String from, String to);

    void deleteByOwner(String owner);
}
