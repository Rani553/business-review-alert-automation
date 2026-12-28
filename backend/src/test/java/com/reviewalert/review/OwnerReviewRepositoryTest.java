package com.reviewalert.review;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

/** The owner API must have no way to read reviews without the owner id: this repository has one query, and it names the owner. */
class OwnerReviewRepositoryTest {

    @Test
    void theOnlyMethodNamesTheOwner() {
        List<String> names = Arrays.stream(OwnerReviewRepository.class.getMethods()).map(Method::getName).toList();

        assertThat(names).containsExactly("findPageForOwner");
    }

    @Test
    void theRepositoryDoesNotInheritTheGenericFinders() {
        assertThat(OwnerReviewRepository.class.getInterfaces()).noneMatch(
                type -> type.getName().startsWith("org.springframework.data.jpa.repository")
                        || type.getName().equals("org.springframework.data.repository.CrudRepository")
                        || type.getName().equals("org.springframework.data.repository.ListCrudRepository"));
    }
}
