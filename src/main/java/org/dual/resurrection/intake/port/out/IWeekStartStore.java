package org.dual.resurrection.intake.port.out;

import java.util.Optional;
import org.dual.resurrection.intake.domain.UserWeekStart;

/** Persistenza del primo giorno della settimana scelto dalla persona corrente. */
public interface IWeekStartStore {

    Optional<UserWeekStart> findMine();

    /** Una riga nuova marcata col proprietario corrente. */
    UserWeekStart newForMe();

    UserWeekStart save(UserWeekStart setting);

    void reassignOwner(String from, String to);

    void deleteByOwner(String owner);
}
