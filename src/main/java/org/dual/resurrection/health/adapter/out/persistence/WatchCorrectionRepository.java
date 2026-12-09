package org.dual.resurrection.health.adapter.out.persistence;

import java.util.Optional;
import org.dual.resurrection.health.domain.UserWatchCorrection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Package-private: solo {@code JpaWatchCorrectionStore} lo vede. */
interface WatchCorrectionRepository extends JpaRepository<UserWatchCorrection, Long> {

    Optional<UserWatchCorrection> findByOwnerKey(String ownerKey);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update UserWatchCorrection e set e.ownerKey = :to where e.ownerKey = :from")
    int reassignOwner(@Param("from") String from, @Param("to") String to);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from UserWatchCorrection e where e.ownerKey = :owner")
    int deleteByOwner(@Param("owner") String owner);
}
