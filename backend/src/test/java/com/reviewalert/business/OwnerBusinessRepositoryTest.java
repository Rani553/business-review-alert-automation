package com.reviewalert.business;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * The owner API must have no way to reach a business without the owner id. A repository that
 * extends JpaRepository would carry findById, getReferenceById, deleteById and findAll along, so
 * this one is a plain marker repository, and this test keeps it that way.
 */
class OwnerBusinessRepositoryTest {

    @Test
    void everyMethodExceptSaveHasTheOwnerIdInItsName() {
        List<String> names = Arrays.stream(OwnerBusinessRepository.class.getMethods()).map(Method::getName).toList();

        assertThat(names).isNotEmpty();
        assertThat(names).filteredOn(name -> !name.equals("save")).allSatisfy(name -> assertThat(name)
                .as("repository method %s must be scoped to the owner", name).contains("OwnerId"));
    }

    @Test
    void theRepositoryDoesNotInheritTheGenericFinders() {
        assertThat(OwnerBusinessRepository.class.getInterfaces()).noneMatch(
                type -> type.getName().startsWith("org.springframework.data.jpa.repository")
                        || type.getName().equals("org.springframework.data.repository.CrudRepository")
                        || type.getName().equals("org.springframework.data.repository.ListCrudRepository"));
    }
}
