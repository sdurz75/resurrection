package org.dual.resurrection.intake.adapter.out.persistence;

import java.util.Optional;
import org.dual.resurrection.intake.domain.UserDayParts;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Package-private: solo {@code JpaDayPartsStore} lo vede. */
interface DayPartsRepository extends JpaRepository<UserDayParts, Long> {

    Optional<UserDayParts> findByOwnerKey(String ownerKey);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update UserDayParts e set e.ownerKey = :to where e.ownerKey = :from")
    int reassignOwner(@Param("from") String from, @Param("to") String to);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from UserDayParts e where e.ownerKey = :owner")
    int deleteByOwner(@Param("owner") String owner);
}
