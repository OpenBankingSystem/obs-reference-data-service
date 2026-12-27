package ua.obs.reference.infrastructure.persistence;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface EntryJpaRepository extends JpaRepository<EntryEntity, EntryId> {
    @Query("select e from EntryEntity e where e.id.directory = :directory")
    List<EntryEntity> all(@Param("directory") String directory);

    @Query("select e from EntryEntity e where e.id.directory = :directory and e.id.code in :codes")
    List<EntryEntity> some(@Param("directory") String directory, @Param("codes") Collection<String> codes);

    /** starts_with and strpos treat the user's text literally, unlike LIKE patterns. */
    @Query(value = """
            select * from reference.directory_entries
             where directory_code = :directory and entry_code > :after and (active or :inactive)
               and (:query = '' or starts_with(lower(entry_code), lower(:query)) or strpos(lower(name), lower(:query)) > 0)
             order by entry_code limit :limit
            """, nativeQuery = true)
    List<EntryEntity> search(@Param("directory") String directory, @Param("query") String query, @Param("inactive") boolean inactive,
            @Param("after") String after, @Param("limit") int limit);

    /** Rows arrive as one JSON array, so a registry of several thousand units is a single statement. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            insert into reference.directory_entries (directory_code, entry_code, name, attributes, active, changed_version)
            select :directory, r.code, r.name, r.attributes, r.active, :version
              from jsonb_to_recordset(cast(:rows as jsonb)) as r(code text, name text, attributes jsonb, active boolean)
            on conflict (directory_code, entry_code) do update
               set name = excluded.name, attributes = excluded.attributes, active = excluded.active, changed_version = excluded.changed_version
            """, nativeQuery = true)
    int upsert(@Param("directory") String directory, @Param("version") long version, @Param("rows") String rows);
}
