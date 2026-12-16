package com.esprit.demopfe.user;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, Long> {
    @Query("select u from User u where lower(trim(u.email)) = lower(trim(:email))")
    List<User> findAllByNormalizedEmail(@Param("email") String email);

    @Query(value = "select exists(select 1 from public.users where lower(trim(email)) = lower(trim(:email)) and id <> :excludedId)", nativeQuery = true)
    boolean emailExists(@Param("email") String email, @Param("excludedId") long excludedId);

    long countByRoleAndActiveTrue(Role role);

    List<User> findAllByManagerId(long managerId);

    @Query("""
            select new com.esprit.demopfe.user.HierarchyNodeResponse(
                u.id, u.firstName, u.lastName, u.role, m.id, u.active, u.email,
                case when u.photoFilename is null then false else true end)
            from User u left join u.manager m
            order by u.id
            """)
    List<HierarchyNodeResponse> findHierarchyNodes();

    // Only the two accounts and their ancestors can affect visibility. UNION also stops cycles.
    @Query(value = """
            WITH RECURSIVE chain(id, manager_id) AS (
                SELECT id, manager_id FROM public.users WHERE id IN (:actorId, :targetId)
                UNION
                SELECT u.id, u.manager_id FROM public.users u JOIN chain c ON u.id = c.manager_id
            )
            SELECT u.* FROM public.users u JOIN chain c ON u.id = c.id
            """, nativeQuery = true)
    List<User> findPhotoContext(@Param("actorId") long actorId, @Param("targetId") long targetId);
}
