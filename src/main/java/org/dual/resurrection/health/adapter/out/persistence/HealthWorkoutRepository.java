package org.dual.resurrection.health.adapter.out.persistence;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import org.dual.resurrection.health.domain.HealthWorkout;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Package-private: solo {@code JpaHealthStore} lo vede. */
interface HealthWorkoutRepository extends JpaRepository<HealthWorkout, Long> {

    List<HealthWorkout> findByOwnerKeyAndStartAtGreaterThanEqualAndStartAtLessThanOrderByStartAtDesc(String ownerKey, Instant from, Instant to);

    List<HealthWorkout> findByOwnerKeyAndExternalIdIn(String ownerKey, Collection<String> externalIds);

    @Query("select min(w.startAt) from HealthWorkout w where w.ownerKey = :owner")
    Instant firstStart(@Param("owner") String owner);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update HealthWorkout e set e.ownerKey = :to where e.ownerKey = :from")
    int reassignOwner(@Param("from") String from, @Param("to") String to);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from HealthWorkout e where e.ownerKey = :owner")
    int deleteByOwner(@Param("owner") String owner);
}
