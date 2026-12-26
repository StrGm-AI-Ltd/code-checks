package com.strgmai.checks.api;

import static com.strgmai.checks.api.model.ProblemCode.INVALID_REQUEST;
import static com.strgmai.checks.api.model.CheckVerdict.NOT_ATTEMPTED;
import static com.strgmai.checks.api.model.ProblemCode.UNKNOWN_DEFAULT_OPEN_API;
import static com.strgmai.checks.api.model.ScoreState.COMPUTED;
import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.Objects.requireNonNull;
import static org.assertj.core.api.Assertions.assertThat;

import com.strgmai.checks.api.model.NotAttemptedReason;
import com.strgmai.checks.api.model.Problem;
import com.strgmai.checks.api.model.Score;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import tools.jackson.databind.node.ObjectNode;
import tools.jackson.dataformat.yaml.YAMLMapper;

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

    private static final String DOCUMENT = "/static/openapi/checks.yaml";

    private static final String ADDED_PROPERTY = "property_added_in_a_later_version";

    private static final String BUILD_CHECK = "builds";

    private static final String HELD_OUT_CHECK = "held-out-tests";

    @Test
    void springsConverterReadsTheExampleScoreWithWhatALaterVersionAdds() throws IOException {
        final var scoreJson = documentExample("ComputedScore");
        scoreJson.put(ADDED_PROPERTY, "any value");
        final var heldOutOutcomeJson = outcomeJson(scoreJson, HELD_OUT_CHECK);
        heldOutOutcomeJson.put("verdict", "NOT_ATTEMPTED");
        heldOutOutcomeJson.put("not_attempted_reason", "REASON_FROM_A_LATER_VERSION");
        final var buildOutcomeJson = outcomeJson(scoreJson, BUILD_CHECK);
        final var buildEvidenceJson = (ObjectNode) buildOutcomeJson.get("evidence");
        buildEvidenceJson.put(ADDED_PROPERTY, "any value");
        final var converter = new JacksonJsonHttpMessageConverter();
        final var inputMessage = jsonMessage(scoreJson.toString());

        final var score = (Score) converter.read(Score.class, inputMessage);

        assertThat(score.getState()).isEqualTo(COMPUTED);
        assertThat(score.getFailureReason()).isNull();
        assertThat(score.getTotalPercent()).isEqualTo(40.0);
        final var heldOutOutcome = score.getCheckOutcomes()
                .stream()
                .filter(outcome -> outcome.getCheckId().equals(HELD_OUT_CHECK))
                .findFirst()
                .orElseThrow();
        assertThat(heldOutOutcome.getVerdict()).isEqualTo(NOT_ATTEMPTED);
        assertThat(heldOutOutcome.getNotAttemptedReason())
                .isEqualTo(NotAttemptedReason.UNKNOWN_DEFAULT_OPEN_API);
    }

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

    private static ObjectNode outcomeJson(final ObjectNode scoreJson, final String checkId) {
        return scoreJson.get("check_outcomes")
                .valueStream()
                .filter(outcomeJson -> outcomeJson.get("check_id").asString().equals(checkId))
                .map(ObjectNode.class::cast)
                .findFirst()
                .orElseThrow();
    }

    private static ObjectNode documentExample(final String exampleName) throws IOException {
        try (var document = requireNonNull(
                ResponseEvolutionTest.class.getResourceAsStream(DOCUMENT),
                DOCUMENT
        )) {
            return (ObjectNode) new YAMLMapper()
                    .readTree(document)
                    .at("/components/examples/" + exampleName + "/value");
        }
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
