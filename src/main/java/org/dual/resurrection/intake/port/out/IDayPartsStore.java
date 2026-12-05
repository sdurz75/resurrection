package org.dual.resurrection.intake.port.out;

import java.util.Optional;
import org.dual.resurrection.intake.domain.UserDayParts;

/** Persistenza delle fasce orarie della persona corrente. */
public interface IDayPartsStore {

    Optional<UserDayParts> findMine();

    /** Una riga nuova marcata col proprietario corrente. */
    UserDayParts newForMe();

    UserDayParts save(UserDayParts parts);

    /** Toglie le fasce personali della persona corrente (tornano quelle di configurazione). */
    void deleteMine();

    void reassignOwner(String from, String to);

    void deleteByOwner(String owner);
}
