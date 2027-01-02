package com.strgmai.checks.api;

import static java.util.Objects.requireNonNull;
import static org.assertj.core.api.Assertions.assertThat;

import com.strgmai.checks.api.model.ScoreRequest;
import com.strgmai.checks.api.model.ScoreValidationRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.dataformat.yaml.YAMLMapper;

/**
 * Each example of each operation's request reads into the generated model without a violation. So the document's
 * constraints accept the requests that it shows, such as one that leaves an optional array out.
 */
class RequestExamplesTest {

    private static final String DOCUMENT = "/static/openapi/checks.yaml";
    private static final String EXAMPLES = "#/components/examples/";
    private static final String APPLICATION_JSON = "application/json";
    private static final String JSON_REQUEST_EXAMPLES =
            "/requestBody/content/application~1json/examples";
    private static final Map<String, Class<?>> REQUEST_MODELS_BY_OPERATION = Map.of(
            "/paths/~1scores/post", ScoreRequest.class,
            "/paths/~1scores~1validate/post", ScoreValidationRequest.class
    );
    private static final YAMLMapper YAML_MAPPER = new YAMLMapper();

    static Stream<Arguments> requestExamples() throws IOException {
        final var document = document();
        return REQUEST_MODELS_BY_OPERATION.entrySet()
                .stream()
                .flatMap(operation -> document.at(operation.getKey() + JSON_REQUEST_EXAMPLES)
                        .valueStream()
                        .map(example -> example.get("$ref")
                                .asString()
                                .substring(EXAMPLES.length()))
                        .map(exampleName -> Arguments.of(exampleName, operation.getValue())));
    }

    @ParameterizedTest
    @MethodSource("requestExamples")
    void readsEachRequestExampleWithoutAViolation(
            final String exampleName,
            final Class<?> requestModel
    ) throws IOException {
        final var exampleValue = document().at("/components/examples/" + exampleName + "/value");
        final var request = YAML_MAPPER.treeToValue(exampleValue, requestModel);

        assertThat(violations(request)).isEmpty();
    }

    @Test
    void coversEveryOperationWithAJsonRequestAndItsExamples() throws IOException {
        final var document = document();
        final var operationsWithJsonRequests = document.get("paths")
                .properties()
                .stream()
                .flatMap(path -> path.getValue()
                        .properties()
                        .stream()
                        .filter(operation -> operation.getValue().has("requestBody"))
                        .filter(operation -> operation.getValue()
                                .at("/requestBody/content")
                                .has(APPLICATION_JSON))
                        .map(operation -> operationPointer(path.getKey(), operation.getKey())))
                .toList();

        assertThat(operationsWithJsonRequests)
                .containsExactlyInAnyOrderElementsOf(REQUEST_MODELS_BY_OPERATION.keySet());
        assertThat(operationsWithJsonRequests)
                .allSatisfy(operation -> assertThat(document.at(operation + JSON_REQUEST_EXAMPLES))
                        .as("%s has no example of its request", operation)
                        .isNotEmpty());
    }

    private static String operationPointer(final String pathTemplate, final String method) {
        return "/paths/%s/%s".formatted(pathTemplate.replace("~", "~0").replace("/", "~1"), method);
    }

    private static JsonNode document() throws IOException {
        try (var document = RequestExamplesTest.class.getResourceAsStream(DOCUMENT)) {
            return YAML_MAPPER.readTree(requireNonNull(document, DOCUMENT));
        }
    }

    private static Set<ConstraintViolation<Object>> violations(final Object request) {
        try (var validatorFactory = Validation.buildDefaultValidatorFactory()) {
            return validatorFactory.getValidator().validate(request);
        }
    }
}
