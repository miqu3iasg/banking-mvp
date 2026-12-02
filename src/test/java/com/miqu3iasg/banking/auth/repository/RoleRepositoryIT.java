package com.miqu3iasg.banking.auth.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.miqu3iasg.banking.auth.domain.Permission;
import com.miqu3iasg.banking.auth.domain.Role;
import com.miqu3iasg.banking.auth.domain.RoleEntity;
import java.util.EnumSet;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Class RoleRepositoryIT. */
@SpringBootTest
@ActiveProfiles("auth-test")
@Testcontainers
class RoleRepositoryIT {

    /** The Container. */
    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:17-alpine")
                    .withDatabaseName("banking_test")
                    .withUsername("test")
                    .withPassword("test")
                    .withReuse(true);

    /** The Role Repository. */
    @Autowired private RoleRepository roleRepository;

    @DynamicPropertySource
    static void configureDataSource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
        registry.add("outbox.processor.enabled", () -> "false");
    }

    @Test
    @Transactional
    void savePersistsRole() {
        String uniqueName =
                "ROLE_TEST_" + UUID.randomUUID().toString().replace("-", "_").substring(0, 16);
        RoleEntity role = createRole(Role.ROLE_USER, uniqueName);

        RoleEntity saved = roleRepository.save(role);

        Optional<RoleEntity> found = roleRepository.findById(saved.getId());
        assertThat(found).isPresent();
        assertThat(found.get().getName()).isEqualTo(Role.ROLE_USER);
    }

    @Test
    @Transactional
    void findByNameReturnsRole() {
        String uniqueName =
                "ROLE_FIND_" + UUID.randomUUID().toString().replace("-", "_").substring(0, 16);
        createRole(Role.ROLE_USER, uniqueName);

        Optional<RoleEntity> found = roleRepository.findByName(Role.ROLE_USER);

        assertThat(found).isPresent();
        assertThat(found.get().getName()).isEqualTo(Role.ROLE_USER);
    }

    @Test
    @Transactional
    void findByNameWhenNotFoundReturnsEmpty() {
        Optional<RoleEntity> found = roleRepository.findByName(Role.ROLE_ADMIN);

        assertThat(found).isEmpty();
    }

    @Test
    @Transactional
    void existsByNameReturnsTrueWhenRoleExists() {
        String uniqueName =
                "ROLE_EXISTS_" + UUID.randomUUID().toString().replace("-", "_").substring(0, 16);
        createRole(Role.ROLE_USER, uniqueName);

        boolean exists = roleRepository.existsByName(Role.ROLE_USER);

        assertThat(exists).isTrue();
    }

    @Test
    @Transactional
    void existsByNameReturnsFalseWhenRoleNotExists() {
        boolean exists = roleRepository.existsByName(Role.ROLE_ADMIN);

        assertThat(exists).isFalse();
    }

    @Test
    @Transactional
    void findAllReturnsAllRoles() {
        String uniqueName1 =
                "ROLE_ALL1_" + UUID.randomUUID().toString().replace("-", "_").substring(0, 16);
        String uniqueName2 =
                "ROLE_ALL2_" + UUID.randomUUID().toString().replace("-", "_").substring(0, 16);
        createRole(Role.ROLE_USER, uniqueName1);
        createRole(Role.ROLE_ADMIN, uniqueName2);

        Iterable<RoleEntity> roles = roleRepository.findAll();

        assertThat(roles).hasSize(2);
    }

    @Test
    @Transactional
    void updateModifiesRole() {
        String uniqueName =
                "ROLE_UPDATE_" + UUID.randomUUID().toString().replace("-", "_").substring(0, 16);
        RoleEntity role = createRole(Role.ROLE_USER, uniqueName);

        role.setDescription("Updated description");
        roleRepository.save(role);

        Optional<RoleEntity> found = roleRepository.findById(role.getId());
        assertThat(found).isPresent();
        assertThat(found.get().getDescription()).isEqualTo("Updated description");
    }

    private RoleEntity createRole(String uniqueName) {
        return createRole(Role.ROLE_USER, uniqueName);
    }

    private RoleEntity createRole(Role roleName, String uniqueName) {
        RoleEntity role =
                RoleEntity.builder()
                        .name(roleName)
                        .description("Test role " + uniqueName)
                        .permissions(EnumSet.of(Permission.ACCOUNT_READ))
                        .mfaRequired(false)
                        .build();
        return roleRepository.save(role);
    }
}
