package ua.obs.reference.infrastructure.persistence;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface RateJpaRepository extends JpaRepository<RateEntity, RateId> {
    @Query("select distinct r.id.date from RateEntity r where r.id.date between :from and :to")
    Set<LocalDate> dates(@Param("from") LocalDate from, @Param("to") LocalDate to);
    @Query("select max(r.id.date) from RateEntity r where r.id.date between :from and :to")
    Optional<LocalDate> latest(@Param("from") LocalDate from, @Param("to") LocalDate to);
    @Query("select r from RateEntity r where r.id.date = :date")
    List<RateEntity> on(@Param("date") LocalDate date);
    @Modifying(flushAutomatically = true, clearAutomatically = true) @Query("delete from RateEntity r where r.id.date = :date")
    int clear(@Param("date") LocalDate date);
    @Query(value = "select 1 from (select pg_advisory_xact_lock(hashtextextended('reference-rates:' || cast(:date as text), 0))) locked", nativeQuery = true)
    Integer lock(@Param("date") LocalDate date);
}
