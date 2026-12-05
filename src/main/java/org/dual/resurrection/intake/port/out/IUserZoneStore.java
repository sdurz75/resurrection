package org.dual.resurrection.intake.port.out;

import java.util.Optional;
import org.dual.resurrection.intake.domain.UserZoneSetting;

/** Persistenza del fuso orario scelto dalla persona corrente. */
public interface IUserZoneStore {

    Optional<UserZoneSetting> findMine();

    /** Una riga nuova marcata col proprietario corrente. */
    UserZoneSetting newForMe();

    UserZoneSetting save(UserZoneSetting setting);

    /** Toglie la scelta della persona corrente (torna il fuso del browser). */
    void deleteMine();

    void reassignOwner(String from, String to);

    void deleteByOwner(String owner);
}
