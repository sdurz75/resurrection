package org.dual.resurrection.intake.adapter.out.persistence;

import java.util.Optional;
import org.dual.resurrection.intake.domain.UserZoneSetting;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Package-private: solo {@code JpaUserZoneStore} lo vede. */
interface UserZoneRepository extends JpaRepository<UserZoneSetting, Long> {

    Optional<UserZoneSetting> findByOwnerKey(String ownerKey);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update UserZoneSetting e set e.ownerKey = :to where e.ownerKey = :from")
    int reassignOwner(@Param("from") String from, @Param("to") String to);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from UserZoneSetting e where e.ownerKey = :owner")
    int deleteByOwner(@Param("owner") String owner);
}
