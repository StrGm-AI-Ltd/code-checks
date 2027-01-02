package com.strgmai.checks.api;

import static java.util.Objects.requireNonNull;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;
import static tools.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES;

import com.strgmai.checks.api.model.ScoreRequest;
import com.strgmai.checks.api.model.ScoreValidationRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.exc.UnrecognizedPropertyException;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;
import tools.jackson.dataformat.yaml.YAMLMapper;

/**
 * Each example of each operation's request reads into the generated model without a violation, and keeps every field
 * that it sets. So the document's constraints accept the requests that it shows, such as one that leaves an optional
 * array out. An example also names no field or enum value that the model doesn't know, which the server refuses.
 */
class RequestExamplesTest {

    private static final String DOCUMENT_PATH = "/static/openapi/checks.yaml";
    private static final String EXAMPLE_REF_PREFIX = "#/components/examples/";
    private static final String JSON_REQUEST_EXAMPLES =
            "/requestBody/content/application~1json/examples";
    private static final String SCORE_REQUEST_EXAMPLE_REF =
            EXAMPLE_REF_PREFIX + "JavaTaskScoreRequest";
    private static final Map<String, Class<?>> REQUEST_MODELS_BY_OPERATION = Map.of(
            "/paths/~1scores/post", ScoreRequest.class,
            "/paths/~1scores~1validate/post", ScoreValidationRequest.class
    );
    private static final YAMLMapper YAML_MAPPER = YAMLMapper.builder()
            .enable(FAIL_ON_UNKNOWN_PROPERTIES)
            .build();
    private static final JsonNode DOCUMENT = document();

    static Stream<Arguments> requestExamples() {
        return REQUEST_MODELS_BY_OPERATION.entrySet()
                .stream()
                .flatMap(operation -> requestExampleArguments(
                        operation.getKey(),
                        operation.getValue()
                ));
    }

    @ParameterizedTest
    @MethodSource("requestExamples")
    void readsEachRequestExampleWithoutAViolationAndKeepsEveryField(
            final String exampleRef,
            final Class<?> requestModel
    ) {
        final var exampleValue = exampleValueOf(exampleRef);

        final var request = YAML_MAPPER.treeToValue(exampleValue, requestModel);

        assertThat(violations(request)).isEmpty();
        assertThat(holdsEveryFieldOf(YAML_MAPPER.valueToTree(request), exampleValue))
                .as("%s reads back with every field and value that it sets", exampleRef)
                .isTrue();
    }

    @Test
    void refusesAnExampleWithAFieldThatTheModelDoesntKnow() {
        final var exampleValue = exampleValueOf(SCORE_REQUEST_EXAMPLE_REF).deepCopy();
        ((ObjectNode) exampleValue.get("checks").get(0)).put("failure_mesage", "a misspelt field");

        assertThatThrownBy(() -> YAML_MAPPER.treeToValue(exampleValue, ScoreRequest.class))
                .isInstanceOf(UnrecognizedPropertyException.class);
    }

    @Test
    void findsAnExampleWithAnEnumValueThatTheModelDoesntKnow() {
        final var exampleValue = exampleValueOf(SCORE_REQUEST_EXAMPLE_REF).deepCopy();
        ((ObjectNode) exampleValue.get("checks").get(0)).put("kind", "COMMANDO");

        final var request = YAML_MAPPER.treeToValue(exampleValue, ScoreRequest.class);

        assertThat(holdsEveryFieldOf(YAML_MAPPER.valueToTree(request), exampleValue)).isFalse();
    }

    @Test
    void coversEveryOperationWithAJsonRequestAndItsExamples() {
        final var operationsWithJsonRequests = DOCUMENT.get("paths")
                .properties()
                .stream()
                .flatMap(path -> jsonRequestOperationsOf(path.getKey(), path.getValue()))
                .toList();

        assertThat(operationsWithJsonRequests)
                .containsExactlyInAnyOrderElementsOf(REQUEST_MODELS_BY_OPERATION.keySet());
        assertThat(operationsWithJsonRequests)
                .allSatisfy(operation -> assertThat(exampleRefsOf(operation))
                        .as("%s has no example of its request", operation)
                        .isNotEmpty());
    }

    private static Stream<Arguments> requestExampleArguments(
            final String operationPointer,
            final Class<?> requestModel
    ) {
        return exampleRefsOf(operationPointer)
                .map(exampleRef -> Arguments.of(exampleRef, requestModel));
    }

    private static Stream<String> exampleRefsOf(final String operationPointer) {
        return DOCUMENT.at(operationPointer + JSON_REQUEST_EXAMPLES)
                .valueStream()
                .map(example -> example.get("$ref").asString());
    }

    private static Stream<String> jsonRequestOperationsOf(
            final String pathTemplate,
            final JsonNode pathItem
    ) {
        return pathItem.properties()
                .stream()
                .filter(operation -> operation.getValue()
                        .at("/requestBody/content")
                        .has(APPLICATION_JSON_VALUE))
                .map(operation -> operationPointer(pathTemplate, operation.getKey()));
    }

    private static String operationPointer(final String pathTemplate, final String method) {
        return "/paths/%s/%s".formatted(pathTemplate.replace("~", "~0").replace("/", "~1"), method);
    }

    private static JsonNode exampleValueOf(final String exampleRef) {
        return DOCUMENT.at(exampleRef.substring(1) + "/value");
    }

    /**
     * Whether the model, written back, holds each field of the example with the same value. The model also writes the
     * defaults that the example leaves out, so it may hold more.
     */
    private static boolean holdsEveryFieldOf(final JsonNode written, final JsonNode example) {
        if (example instanceof ObjectNode exampleObject) {
            return written instanceof ObjectNode writtenObject && exampleObject.properties()
                    .stream()
                    .allMatch(field -> holdsField(writtenObject, field.getKey(), field.getValue()));
        }
        if (example instanceof ArrayNode exampleArray) {
            return written instanceof ArrayNode writtenArray
                    && writtenArray.size() == exampleArray.size()
                    && IntStream.range(0, exampleArray.size())
                    .allMatch(index -> holdsEveryFieldOf(
                            writtenArray.get(index),
                            exampleArray.get(index)
                    ));
        }
        return example.asString().equals(written.asString());
    }

    private static boolean holdsField(
            final ObjectNode writtenObject,
            final String fieldName,
            final JsonNode exampleFieldValue
    ) {
        return writtenObject.has(fieldName)
                && holdsEveryFieldOf(writtenObject.get(fieldName), exampleFieldValue);
    }

    private static JsonNode document() {
        try (var document = RequestExamplesTest.class.getResourceAsStream(DOCUMENT_PATH)) {
            return YAML_MAPPER.readTree(requireNonNull(document, DOCUMENT_PATH));
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static Set<ConstraintViolation<Object>> violations(final Object request) {
        try (var validatorFactory = Validation.buildDefaultValidatorFactory()) {
            return validatorFactory.getValidator().validate(request);
        }
    }
}
