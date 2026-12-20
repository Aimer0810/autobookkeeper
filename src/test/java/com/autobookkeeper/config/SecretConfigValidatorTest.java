package com.autobookkeeper.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SecretConfigValidatorTest {

    @Test
    void failsFastWhenSecretsAreMissing() {
        MockEnvironment environment = new MockEnvironment();
        SecretConfigValidator validator = new SecretConfigValidator(environment);

        assertThatThrownBy(validator::afterPropertiesSet)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("VISION_API_KEY")
                .hasMessageContaining("AUTOBOOKKEEPER_API_TOKEN")
                .hasMessageContaining("AUTOBOOKKEEPER_INVITE_CODE");
    }

    @Test
    void rejectsPlaceholderApiKey() {
        MockEnvironment environment = completeEnvironment().withProperty("autobookkeeper.ai.api-key", "{{API_KEY}}");
        SecretConfigValidator validator = new SecretConfigValidator(environment);

        assertThatThrownBy(validator::afterPropertiesSet)
                .hasMessageContaining("VISION_API_KEY");
    }

    @Test
    void passesWhenAllSecretsArePresent() {
        SecretConfigValidator validator = new SecretConfigValidator(completeEnvironment());
        assertThatCode(validator::afterPropertiesSet).doesNotThrowAnyException();
    }

    @Test
    void acceptsMultipleInviteCodesInsteadOfSingleCode() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("autobookkeeper.ai.api-key", "key")
                .withProperty("autobookkeeper.api-token", "token")
                .withProperty("autobookkeeper.invite-codes", "a,b");
        SecretConfigValidator validator = new SecretConfigValidator(environment);
        assertThatCode(validator::afterPropertiesSet).doesNotThrowAnyException();
    }

    private MockEnvironment completeEnvironment() {
        return new MockEnvironment()
                .withProperty("autobookkeeper.ai.api-key", "test-key")
                .withProperty("autobookkeeper.api-token", "test-token")
                .withProperty("autobookkeeper.invite-code", "test-invite");
    }
}
