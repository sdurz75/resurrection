package org.dual.resurrection.health.adapter.out.persistence;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import org.dual.resurrection.health.domain.HealthDay;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Package-private: solo {@code JpaHealthStore} lo vede. */
interface HealthDayRepository extends JpaRepository<HealthDay, Long> {

    List<HealthDay> findByOwnerKeyAndLocalDateBetweenOrderByLocalDate(String ownerKey, LocalDate from, LocalDate to);

    List<HealthDay> findByOwnerKeyAndLocalDateIn(String ownerKey, Collection<LocalDate> dates);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update HealthDay e set e.ownerKey = :to where e.ownerKey = :from")
    int reassignOwner(@Param("from") String from, @Param("to") String to);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from HealthDay e where e.ownerKey = :owner")
    int deleteByOwner(@Param("owner") String owner);
}
