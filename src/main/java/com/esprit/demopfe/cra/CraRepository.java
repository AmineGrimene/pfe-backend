package com.esprit.demopfe.cra;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CraRepository extends JpaRepository<Cra, Long> {
    Optional<Cra> findByUserIdAndYearAndMonth(long userId, int year, int month);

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
