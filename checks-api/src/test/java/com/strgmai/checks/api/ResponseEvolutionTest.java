package com.strgmai.checks.api;

import static com.strgmai.checks.api.model.CancelReason.CLIENT;
import static com.strgmai.checks.api.model.CheckDisclosure.SUMMARY;
import static com.strgmai.checks.api.model.ProblemCode.INVALID_REQUEST;
import static com.strgmai.checks.api.model.CheckVerdict.NOT_ATTEMPTED;
import static com.strgmai.checks.api.model.FailureCategory.COMMAND_FAILED;
import static com.strgmai.checks.api.model.ProblemCode.UNKNOWN_DEFAULT_OPEN_API;
import static com.strgmai.checks.api.model.ScoreState.CANCELED;
import static com.strgmai.checks.api.model.ScoreState.COMPUTED;
import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.Objects.requireNonNull;
import static org.assertj.core.api.Assertions.assertThat;

import com.strgmai.checks.api.model.CheckOutcome;
import com.strgmai.checks.api.model.CheckRequest;
import com.strgmai.checks.api.model.DeclaredArchive;
import com.strgmai.checks.api.model.DeclaredArchiveRequest;
import com.strgmai.checks.api.model.FailureCategory;
import com.strgmai.checks.api.model.NotAttemptedReason;
import com.strgmai.checks.api.model.Problem;
import com.strgmai.checks.api.model.Score;
import com.strgmai.checks.api.model.ScoreValidationRequest;
import com.strgmai.checks.api.model.ScoringMethod;
import com.strgmai.checks.api.model.ScoringMethodList;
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

    private static final String BUILD_CHECK_ID = "builds";

    private static final String HELD_OUT_CHECK_ID = "held-out-tests";

    private static final String UNIT_TESTS_CHECK_ID = "unit-tests";

    private static final String VALIDATION_EXAMPLE = "JavaTaskValidationRequest";

    private static final String CHECK_REQUEST_WITHOUT_DEFAULTED_FIELDS = """
            {
              "check_id": "builds",
              "name": "It builds",
              "kind": "COMMAND",
              "points": 10,
              "time_limit_seconds": 900,
              "image": "ghcr.io/strgm-ai/jdk21@sha256:5f0c2c4d8a1e9b7f3d6a0e2c4b8d1f7a9e3c5b0d2f4a6c8e1b3d5f7a9c0e2b4d",
              "argv": ["gradle", "assemble", "--offline"]
            }
            """;

    private static final long CHECK_FILES_SIZE_BYTES = 12288;

    private static final String HELD_OUT_FAILURE_MESSAGE =
            "The ledger's balances are wrong after some transfers";

    private static final String POINTS_FRACTION = "points-fraction";

    private static final String FAILURE_CATEGORY = "failure_category";

    private static final String CATEGORY_FROM_A_LATER_VERSION = "CATEGORY_FROM_A_LATER_VERSION";

    private static final String POINTS_FRACTION_VERSION = "1.0.0";

    @Test
    void springsConverterReadsTheExampleScoreWithWhatALaterVersionAdds() throws IOException {
        final var scoreJson = documentExample("ComputedScore");
        scoreJson.put(ADDED_PROPERTY, "any value");
        final var heldOutOutcomeJson = outcomeJsonFor(scoreJson, HELD_OUT_CHECK_ID);
        heldOutOutcomeJson.put("verdict", "NOT_ATTEMPTED");
        heldOutOutcomeJson.put("not_attempted_reason", "REASON_FROM_A_LATER_VERSION");
        final var buildOutcomeJson = outcomeJsonFor(scoreJson, BUILD_CHECK_ID);
        ((ObjectNode) buildOutcomeJson.get("evidence")).put(ADDED_PROPERTY, "any value");
        final var converter = new JacksonJsonHttpMessageConverter();
        final var inputMessage = jsonMessage(scoreJson.toString());

        final var score = (Score) converter.read(Score.class, inputMessage);

        assertThat(score.getState()).isEqualTo(COMPUTED);
        assertThat(score.getFailureReason()).isNull();
        assertThat(score.getTotalPercent()).isEqualTo(40.0);
        final var heldOutOutcome = score.getCheckOutcomes()
                .stream()
                .filter(outcome -> outcome.getCheckId().equals(HELD_OUT_CHECK_ID))
                .findFirst()
                .orElseThrow();
        assertThat(heldOutOutcome.getVerdict()).isEqualTo(NOT_ATTEMPTED);
        assertThat(heldOutOutcome.getNotAttemptedReason())
                .isEqualTo(NotAttemptedReason.UNKNOWN_DEFAULT_OPEN_API);
        assertThat(score.getArchives().getCheckFiles())
                .isInstanceOf(DeclaredArchive.class)
                .extracting(DeclaredArchive::getSizeBytes)
                .isEqualTo(CHECK_FILES_SIZE_BYTES);
        assertThat(score.getArchives().getGoldenResults()).isNull();
    }

    @Test
    void springsConverterReadsTheFailedChecksCategoryAndACategoryThatALaterVersionAdds()
            throws IOException {
        final var scoreJson = documentExample("ComputedScore");
        final var unitTestsOutcomeJson = outcomeJsonFor(scoreJson, UNIT_TESTS_CHECK_ID);
        unitTestsOutcomeJson.put(FAILURE_CATEGORY, CATEGORY_FROM_A_LATER_VERSION);
        final var converter = new JacksonJsonHttpMessageConverter();
        final var inputMessage = jsonMessage(scoreJson.toString());

        final var score = (Score) converter.read(Score.class, inputMessage);

        assertThat(outcomeFor(score, HELD_OUT_CHECK_ID))
                .extracting(CheckOutcome::getFailureCategory, CheckOutcome::getFailureMessage)
                .containsExactly(COMMAND_FAILED, HELD_OUT_FAILURE_MESSAGE);
        assertThat(outcomeFor(score, UNIT_TESTS_CHECK_ID).getFailureCategory())
                .isEqualTo(FailureCategory.UNKNOWN_DEFAULT_OPEN_API);
        assertThat(outcomeFor(score, BUILD_CHECK_ID).getFailureCategory()).isNull();
    }

    @Test
    void springsConverterReadsTheScoringMethodsWithWhatALaterVersionAdds() throws IOException {
        final var scoringMethodsJson = documentExample("ScoringMethodListWithOne");
        final var scoringMethodJson = (ObjectNode) scoringMethodsJson.get("scoring_methods").get(0);
        scoringMethodJson.put(ADDED_PROPERTY, "any value");
        final var converter = new JacksonJsonHttpMessageConverter();
        final var inputMessage = jsonMessage(scoringMethodsJson.toString());

        final var scoringMethods = (ScoringMethodList) converter.read(
                ScoringMethodList.class,
                inputMessage
        );

        assertThat(scoringMethods.getScoringMethods())
                .singleElement()
                .extracting(ScoringMethod::getName, ScoringMethod::getVersion)
                .containsExactly(POINTS_FRACTION, POINTS_FRACTION_VERSION);
    }

    @Test
    void springsConverterReadsTheCanceledScoresReasonAndANullCause() throws IOException {
        final var converter = new JacksonJsonHttpMessageConverter();
        final var inputMessage = jsonMessage(documentExample("CanceledScore").toString());

        final var score = (Score) converter.read(Score.class, inputMessage);

        assertThat(score.getState()).isEqualTo(CANCELED);
        assertThat(score.getCancelReason()).isEqualTo(CLIENT);
        assertThat(score.getCheckOutcomes())
                .singleElement()
                .extracting(CheckOutcome::getNotRunnableCause)
                .isNull();
    }

    @Test
    void springsConverterReadsTheValidationExampleWithoutAFinalWorkspace() throws IOException {
        final var converter = new JacksonJsonHttpMessageConverter();
        final var inputMessage = jsonMessage(documentExample(VALIDATION_EXAMPLE).toString());

        final var validationRequest = (ScoreValidationRequest) converter.read(
                ScoreValidationRequest.class,
                inputMessage
        );

        assertThat(validationRequest.getChecks())
                .extracting(CheckRequest::getCheckId)
                .containsExactly(BUILD_CHECK_ID, UNIT_TESTS_CHECK_ID, HELD_OUT_CHECK_ID);
        assertThat(requireNonNull(validationRequest.getArchives()).getCheckFiles())
                .extracting(DeclaredArchiveRequest::getSizeBytes)
                .isEqualTo(CHECK_FILES_SIZE_BYTES);
    }

    @Test
    void aCheckRequestWithoutItsDefaultedFieldsIsSummaryWithNoHosts() throws IOException {
        final var converter = new JacksonJsonHttpMessageConverter();
        final var inputMessage = jsonMessage(CHECK_REQUEST_WITHOUT_DEFAULTED_FIELDS);

        final var checkRequest = (CheckRequest) converter.read(CheckRequest.class, inputMessage);

        assertThat(checkRequest.getDisclosure()).isEqualTo(SUMMARY);
        assertThat(checkRequest.getAllowlist()).isEmpty();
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

    private static CheckOutcome outcomeFor(final Score score, final String checkId) {
        return score.getCheckOutcomes()
                .stream()
                .filter(outcome -> outcome.getCheckId().equals(checkId))
                .findFirst()
                .orElseThrow();
    }

    private static ObjectNode outcomeJsonFor(final ObjectNode scoreJson, final String checkId) {
        return scoreJson.get("check_outcomes")
                .valueStream()
                .filter(checkOutcomeJson -> checkOutcomeJson.get("check_id")
                        .asString()
                        .equals(checkId))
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
