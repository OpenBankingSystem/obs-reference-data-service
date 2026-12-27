package ua.obs.reference.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface DirectoryJpaRepository extends JpaRepository<DirectoryEntity, String> {
    @Query(value = "select 1 from (select pg_advisory_xact_lock(hashtextextended('reference:' || :directory, 0))) locked", nativeQuery = true)
    Integer lock(@Param("directory") String directory);
}
