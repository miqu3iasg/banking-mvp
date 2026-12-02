package com.miqu3iasg.banking.auth.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Class RoleEntityTest. */
class RoleEntityTest {

    @Test
    void builderCreatesValidRole() {
        UUID id = UUID.randomUUID();

        String name = "ROLE_USER";

        String description = "Standard user role";

        RoleEntity role =
                RoleEntity.builder()
                        .id(id)
                        .name(Role.valueOf(name))
                        .description(description)
                        .mfaRequired(false)
                        .build();

        assertEquals(id, role.getId());
        assertEquals(Role.ROLE_USER, role.getName());
        assertEquals(description, role.getDescription());
        assertFalse(role.isMfaRequired());
    }

    @Test
    void permissionsSetContainsAllPermissions() {
        var permissions = EnumSet.of(Permission.ACCOUNT_READ, Permission.USER_READ);

        RoleEntity role = RoleEntity.builder().permissions(permissions).build();

        assertEquals(2, role.getPermissions().size());
        assertTrue(role.getPermissions().contains(Permission.ACCOUNT_READ));
        assertTrue(role.getPermissions().contains(Permission.USER_READ));
    }

    @Test
    void mfaRequiredReturnsCorrectValue() {
        RoleEntity roleWithMfa = RoleEntity.builder().mfaRequired(true).build();

        RoleEntity roleWithoutMfa = RoleEntity.builder().mfaRequired(false).build();

        assertTrue(roleWithMfa.isMfaRequired());
        assertFalse(roleWithoutMfa.isMfaRequired());
    }
}
