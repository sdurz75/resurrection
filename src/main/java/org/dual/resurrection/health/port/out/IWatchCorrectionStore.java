package org.dual.resurrection.health.port.out;

import java.util.Optional;
import org.dual.resurrection.health.domain.UserWatchCorrection;

/** Persistenza della scelta raw/corretto della persona corrente. */
public interface IWatchCorrectionStore {

    Optional<UserWatchCorrection> findMine();

    /** Una riga nuova marcata col proprietario corrente. */
    UserWatchCorrection newForMe();

    UserWatchCorrection save(UserWatchCorrection setting);

    void reassignOwner(String from, String to);

    void deleteByOwner(String owner);
}
