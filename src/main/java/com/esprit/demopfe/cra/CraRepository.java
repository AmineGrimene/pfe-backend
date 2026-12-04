package com.esprit.demopfe.cra;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CraRepository extends JpaRepository<Cra, Long> {
    Optional<Cra> findByUserIdAndYearAndMonth(long userId, int year, int month);

    @Query("""
            select owner.id as userId, owner.firstName as firstName, owner.lastName as lastName,
                   cra.status as status
            from User owner
            left join Cra cra on cra.user = owner and cra.year = :year and cra.month = :month
            where owner.manager.id = :managerId and owner.active = true
            order by owner.id
            """)
    List<DashboardRow> findDashboardRows(@Param("managerId") long managerId,
                                         @Param("year") int year, @Param("month") int month);

    interface DashboardRow {
        long getUserId();
        String getFirstName();
        String getLastName();
        CraStatus getStatus();
    }

    @Query("""
            select new com.esprit.demopfe.cra.CraHistoryResponse(
                cra.year, cra.month, cra.status, sum(entry.fraction))
            from Cra cra join cra.user owner
            left join CraEntry entry on entry.cra = cra
            where owner.id = :ownerId and owner.manager.id = :managerId
            group by cra.id, cra.year, cra.month, cra.status
            order by cra.year desc, cra.month desc
            """)
    List<CraHistoryResponse> findHistoryForDirectManager(@Param("ownerId") long ownerId,
                                                        @Param("managerId") long managerId);

    @Query("""
            select new com.esprit.demopfe.cra.SubmittedCraResponse(
                cra.id, owner.id, owner.firstName, owner.lastName, cra.year, cra.month, cra.status)
            from Cra cra join cra.user owner
            where owner.manager.id = :managerId and cra.status = :status
            order by cra.year, cra.month, cra.id
            """)
    List<SubmittedCraResponse> findByManagerAndStatus(@Param("managerId") long managerId,
                                                      @Param("status") CraStatus status);
}
