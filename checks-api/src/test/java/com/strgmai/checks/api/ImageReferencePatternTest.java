package com.strgmai.checks.api;

import static java.util.Objects.requireNonNull;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import tools.jackson.dataformat.yaml.YAMLMapper;

/**
 * An image reference names its registry as its first part, as Docker reads one. So a reference that Docker would pull
 * from Docker Hub doesn't match, and the registries' ceiling sees the registry that the runtime pulls from.
 */
class ImageReferencePatternTest {

    private static final String DOCUMENT = "/static/openapi/checks.yaml";

    private static final String DIGEST = "@sha256:" + "a".repeat(64);

    private static final List<String> REFERENCES_WITH_A_REGISTRY = List.of(
            "ghcr.io/strgm-ai/jdk21",
            "localhost/tools",
            "localhost:5000/team/tools",
            "nexus:5000/jdk",
            "192.0.2.10:5000/jdk",
            "registry.example.org/team/tools"
    );

    private static final List<String> REFERENCES_THAT_DOCKER_PULLS_FROM_DOCKER_HUB = List.of(
            "ubuntu",
            "team/tools",
            "nexus/jdk"
    );

    private static final List<String> MALFORMED_REFERENCES = List.of(
            "nexus:5000",
            "-bad.io/tools",
            "ghcr.io",
            "Ghcr.io/tools"
    );

    @Test
    void aReferenceWhoseFirstPartIsARegistryMatches() throws IOException {
        final var imageReference = imageReferencePattern();

        assertThat(REFERENCES_WITH_A_REGISTRY)
                .allSatisfy(reference -> assertThat(matchesWithADigest(imageReference, reference))
                        .as(reference)
                        .isTrue());
    }

    @Test
    void aReferenceThatDockerPullsFromDockerHubDoesntMatch() throws IOException {
        final var imageReference = imageReferencePattern();

        assertThat(REFERENCES_THAT_DOCKER_PULLS_FROM_DOCKER_HUB)
                .allSatisfy(reference -> assertThat(matchesWithADigest(imageReference, reference))
                        .as(reference)
                        .isFalse());
    }

    @Test
    void aMalformedReferenceDoesntMatch() throws IOException {
        final var imageReference = imageReferencePattern();

        assertThat(MALFORMED_REFERENCES)
                .allSatisfy(reference -> assertThat(matchesWithADigest(imageReference, reference))
                        .as(reference)
                        .isFalse());
    }

    private static boolean matchesWithADigest(
            final Pattern imageReference,
            final String reference
    ) {
        return imageReference.matcher(reference + DIGEST).matches();
    }

    private static Pattern imageReferencePattern() throws IOException {
        try (var document = requireNonNull(
                ImageReferencePatternTest.class.getResourceAsStream(DOCUMENT),
                DOCUMENT
        )) {
            return Pattern.compile(new YAMLMapper()
                    .readTree(document)
                    .at("/components/schemas/ImageReference/pattern")
                    .asString());
        }
    }
}
