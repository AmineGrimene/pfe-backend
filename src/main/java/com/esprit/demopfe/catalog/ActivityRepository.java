package com.esprit.demopfe.catalog;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ActivityRepository extends JpaRepository<Activity, Long> {
    List<Activity> findAllByOrderByIdAsc();

    List<Activity> findAllByActiveTrueOrderByIdAsc();
}
