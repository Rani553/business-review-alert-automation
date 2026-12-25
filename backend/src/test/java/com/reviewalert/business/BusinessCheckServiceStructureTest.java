package com.reviewalert.business;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import com.reviewalert.review.JdbcReviewStore;

/**
 * A business check must not run inside one database transaction: that would hold a connection
 * open during the Groq and Telegram calls. Each save is its own short transaction.
 */
class BusinessCheckServiceStructureTest {

    private static boolean isTransactional(AnnotatedElement element) {
        return Arrays.stream(element.getAnnotations())
                .anyMatch(annotation -> annotation.annotationType().getSimpleName().equals("Transactional"));
    }

    @Test
    void theServiceAndItsMethodsAreNotTransactional() {
        assertThat(isTransactional(BusinessCheckService.class)).isFalse();
        assertThat(Arrays.stream(BusinessCheckService.class.getDeclaredMethods()).filter(this::transactional))
                .isEmpty();
    }

    @Test
    void theStoreMethodsAreNotTransactionalEither() {
        assertThat(isTransactional(JdbcReviewStore.class)).isFalse();
        assertThat(Arrays.stream(JdbcReviewStore.class.getDeclaredMethods()).filter(this::transactional)).isEmpty();
    }

    @Test
    void theServiceDoesNotDependOnAnyTransactionApi() {
        Stream<Class<?>> types = Stream.concat(
                Arrays.stream(BusinessCheckService.class.getDeclaredFields()).map(field -> field.getType()),
                Arrays.stream(BusinessCheckService.class.getDeclaredConstructors())
                        .flatMap(constructor -> Arrays.stream(constructor.getParameterTypes())));

        assertThat(types.map(Class::getName)).noneMatch(name -> name.contains(".transaction."));
    }

    private boolean transactional(Method method) {
        return isTransactional(method);
    }
}
