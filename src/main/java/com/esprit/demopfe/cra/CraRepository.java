package com.esprit.demopfe.cra;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CraRepository extends JpaRepository<Cra, Long> {
    Optional<Cra> findByUserIdAndYearAndMonth(long userId, int year, int month);
}
