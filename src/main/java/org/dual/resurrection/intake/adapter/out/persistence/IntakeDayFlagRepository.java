package org.dual.resurrection.intake.adapter.out.persistence;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.dual.resurrection.intake.domain.IntakeDayFlag;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Package-private: solo {@code JpaIntakeDayFlagStore} lo vede. */
interface IntakeDayFlagRepository extends JpaRepository<IntakeDayFlag, Long> {

    Optional<IntakeDayFlag> findByOwnerKeyAndLocalDate(String ownerKey, LocalDate localDate);

    List<IntakeDayFlag> findByOwnerKeyAndLocalDateBetween(String ownerKey, LocalDate from, LocalDate to);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update IntakeDayFlag e set e.ownerKey = :to where e.ownerKey = :from")
    int reassignOwner(@Param("from") String from, @Param("to") String to);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from IntakeDayFlag e where e.ownerKey = :owner")
    int deleteByOwner(@Param("owner") String owner);
}
