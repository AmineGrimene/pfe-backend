package com.esprit.demopfe.cra;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CraEntryRepository extends JpaRepository<CraEntry, Long> {
    boolean existsByCraId(long craId);

    List<CraEntry> findAllByCraIdOrderByDateAscIdAsc(long craId);

    List<CraEntry> findAllByCraIdAndDateAndIdNot(long craId, LocalDate date, long excludedId);

    Optional<CraEntry> findByCraIdAndId(long craId, long id);
}
