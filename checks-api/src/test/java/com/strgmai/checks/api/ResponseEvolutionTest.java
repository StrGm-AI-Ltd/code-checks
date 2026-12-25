package com.strgmai.checks.api;

import static com.strgmai.checks.api.model.ProblemCode.INVALID_REQUEST;
import static com.strgmai.checks.api.model.ProblemCode.UNKNOWN_DEFAULT_OPEN_API;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;

import com.strgmai.checks.api.model.Problem;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;

/**
 * A client reads a response that has gained a property, or an enum value, in a minor version: the document's evolution
 * rule.
 */
class ResponseEvolutionTest {

    private static final String PROBLEM_JSON_FROM_A_LATER_VERSION = """
            {
              "type": "tag:strgm-ai.com,2026:code-checks:problem:invalid-request",
              "title": "The request isn't valid",
              "status": 400,
              "code": "INVALID_REQUEST",
              "property_added_in_a_later_version": {"any": "value"}
            }
            """;

    private static final String PROBLEM_JSON_WITH_A_CODE_FROM_A_LATER_VERSION = """
            {
              "type": "tag:strgm-ai.com,2026:code-checks:problem:code-from-a-later-version",
              "title": "A problem that no version of this API will add",
              "status": 400,
              "code": "CODE_FROM_A_LATER_VERSION"
            }
            """;

    @Test
    void springsConverterReadsAProblemWithAPropertyThatItDoesntKnow() throws IOException {
        final var converter = new JacksonJsonHttpMessageConverter();
        final var inputMessage = jsonMessage(PROBLEM_JSON_FROM_A_LATER_VERSION);

        final var problem = (Problem) converter.read(Problem.class, inputMessage);

        assertThat(problem.getCode()).isEqualTo(INVALID_REQUEST);
    }

    @Test
    void springsConverterReadsACodeThatItDoesntKnowAsUnknown() throws IOException {
        final var converter = new JacksonJsonHttpMessageConverter();
        final var inputMessage = jsonMessage(PROBLEM_JSON_WITH_A_CODE_FROM_A_LATER_VERSION);

        final var problem = (Problem) converter.read(Problem.class, inputMessage);

        assertThat(problem.getCode()).isEqualTo(UNKNOWN_DEFAULT_OPEN_API);
    }

    private static HttpInputMessage jsonMessage(final String body) {
        return new HttpInputMessage() {
            @Override
            public InputStream getBody() {
                return new ByteArrayInputStream(body.getBytes(UTF_8));
            }

            @Override
            public HttpHeaders getHeaders() {
                return new HttpHeaders();
            }
        };
    }
}
