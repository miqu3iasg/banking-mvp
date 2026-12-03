package com.miqu3iasg.banking.auth.repository;

import com.miqu3iasg.banking.auth.domain.Role;
import com.miqu3iasg.banking.auth.domain.RoleEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/** Interface RoleRepository. */
@Repository
public interface RoleRepository extends JpaRepository<RoleEntity, UUID> {

    Optional<RoleEntity> findByName(Role name);

    boolean existsByName(Role name);
}
