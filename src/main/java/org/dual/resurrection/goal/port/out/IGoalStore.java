package org.dual.resurrection.goal.port.out;

import java.util.Optional;
import org.dual.resurrection.goal.domain.Goal;

/** Persistenza degli obiettivi della persona corrente. */
public interface IGoalStore {

    Optional<Goal> findMine();

    /** Una riga nuova marcata col proprietario corrente. */
    Goal newForMe();

    Goal save(Goal goal);

    void reassignOwner(String from, String to);

    void deleteByOwner(String owner);
}
