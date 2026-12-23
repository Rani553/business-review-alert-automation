package com.reviewalert.business;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(OutputCaptureExtension.class)
class ActiveBusinessLoggerTest {

    @Test
    void logsOnlyIdAndNameOfActiveBusinesses(CapturedOutput output) {
        Business mashi = new Business("Mashi Biryani World", "secret-place-id", "secret-chat-id");
        ReflectionTestUtils.setField(mashi, "id", 14);
        BusinessRepository repository = mock(BusinessRepository.class);
        when(repository.findByStatus("active")).thenReturn(List.of(mashi));

        new ActiveBusinessLogger(repository).run(null);

        assertThat(output.getOut()).contains("id=14, name=Mashi Biryani World");
        assertThat(output.getOut()).doesNotContain("secret-place-id").doesNotContain("secret-chat-id");
    }

    @Test
    void logsNothingWhenThereAreNoActiveBusinesses(CapturedOutput output) {
        BusinessRepository repository = mock(BusinessRepository.class);
        when(repository.findByStatus("active")).thenReturn(List.of());

        new ActiveBusinessLogger(repository).run(null);

        assertThat(output.getOut()).doesNotContain("Active business");
    }
}
