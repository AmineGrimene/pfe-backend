package com.esprit.demopfe.catalog;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface ActivityRepository extends JpaRepository<Activity, Long> {
    List<Activity> findAllByOrderByIdAsc();

    List<Activity> findAllByTypeAndActiveTrueOrderByIdAsc(ActivityType type);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Activity> findActivityById(long id);
}
