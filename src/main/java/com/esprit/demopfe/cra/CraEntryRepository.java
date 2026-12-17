package com.esprit.demopfe.cra;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CraEntryRepository extends JpaRepository<CraEntry, Long> {
    boolean existsByCraId(long craId);

    List<CraEntry> findAllByCraIdOrderByDateAscIdAsc(long craId);

    @Query("""
            select e from CraEntry e
            join fetch e.activity
            join fetch e.project
            where e.cra.user.id = :ownerId and e.cra.status = :status
              and e.date >= :start and e.date < :end
            order by e.date, e.project.id, e.activity.id
            """)
    List<CraEntry> findHistoryEntries(@Param("ownerId") long ownerId, @Param("status") CraStatus status,
                                      @Param("start") LocalDate start, @Param("end") LocalDate end);

    @Query("""
            select new com.esprit.demopfe.cra.CraPdfData$Line(
                entry.date, project.name, activity.name, activity.type, entry.fraction, entry.comment)
            from CraEntry entry
            left join entry.project project
            join entry.activity activity
            where entry.cra.id = :craId
            order by entry.date, entry.id
            """)
    List<CraPdfData.Line> findPdfLines(@Param("craId") long craId);

    List<CraEntry> findAllByCraIdAndDateAndIdNot(long craId, LocalDate date, long excludedId);

    Optional<CraEntry> findByCraIdAndId(long craId, long id);
}
