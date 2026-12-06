// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.core.preprocessor;

import static io.github.lemon_ant.jharmonizer.core.files_handler.SrcFileCreator.createSrcFile;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import io.github.lemon_ant.jharmonizer.core.files_handler.OriginalSrcFile;
import java.nio.file.Path;
import lombok.NonNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class JavaUnicodeSourceTranslatorTest {
    private static final String ESCAPED_SURROGATE_PAIR_IN_TEXT = "a\\uuD83D\\uDE00z";
    private static final Path SRC_PATH = Path.of("Sample.java");

    @ParameterizedTest
    @ValueSource(ints = {2, 7, 9, 13})
    void findTranslatedOffset_insideEscape_rejectsPartialSpelling(int originalOffset) {
        // Given
        UnicodeTranslatedSrcFile unicodeTranslatedSrcFile =
                JavaUnicodeSourceTranslator.translate(createSrcFile(ESCAPED_SURROGATE_PAIR_IN_TEXT, SRC_PATH));

        // When / Then
        assertThatIllegalArgumentException()
                .isThrownBy(() -> unicodeTranslatedSrcFile.findTranslatedOffset(originalOffset));
    }

    @Test
    void translate_adjacentEscapedSurrogates_mapsUtf16BoundariesInBothDirections() {
        // Given
        int[] originalBoundaries = {0, 1, 8, 14, 15};
        OriginalSrcFile originalSrcFile = createSrcFile(ESCAPED_SURROGATE_PAIR_IN_TEXT, SRC_PATH);

        // When
        UnicodeTranslatedSrcFile unicodeTranslatedSrcFile = JavaUnicodeSourceTranslator.translate(originalSrcFile);

        // Then
        assertThat(unicodeTranslatedSrcFile.getPath()).isEqualTo(SRC_PATH);
        assertThat(unicodeTranslatedSrcFile.getOriginalSrcCode()).isSameAs(originalSrcFile.getOriginalSrcCode());
        assertThat(unicodeTranslatedSrcFile.getTranslatedSrcCode()).isEqualTo("a😀z");
        assertThat(unicodeTranslatedSrcFile.readTranslatedRange(1, 14)).isEqualTo("😀");
        assertThat(unicodeTranslatedSrcFile.readTranslatedRange(14, 15)).isEqualTo("z");
        assertThat(unicodeTranslatedSrcFile.readTranslatedRange(15, 15)).isEmpty();
        for (int translatedOffset = 0; translatedOffset < originalBoundaries.length; translatedOffset++) {
            int originalOffset = originalBoundaries[translatedOffset];
            assertThat(unicodeTranslatedSrcFile.findTranslatedOffset(originalOffset))
                    .isEqualTo(translatedOffset);
            assertThat(unicodeTranslatedSrcFile.findOriginalOffset(translatedOffset))
                    .isEqualTo(originalOffset);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"\\u", "\\uuu000", "\\u12G4", "\\u１２３４", "\\u+123"})
    void translate_malformedEligibleEscape_rejectsSource(@NonNull String originalSrcCode) {
        // Given
        String prefix = "\\\\u!\\u0061";
        OriginalSrcFile originalSrcFile = createSrcFile(prefix + originalSrcCode, SRC_PATH);

        // When / Then
        assertThatIllegalArgumentException()
                .isThrownBy(() -> JavaUnicodeSourceTranslator.translate(originalSrcFile))
                .withMessageContaining("offset " + prefix.length());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "class Sample {}", "\\n", "\\\\u0040", "\\\\u!"})
    void translate_noEligibleEscapes_reusesOriginalText(@NonNull String originalSrcCode) {
        // Given
        OriginalSrcFile originalSrcFile = createSrcFile(originalSrcCode, SRC_PATH);

        // When
        UnicodeTranslatedSrcFile unicodeTranslatedSrcFile = JavaUnicodeSourceTranslator.translate(originalSrcFile);

        // Then
        assertThat(unicodeTranslatedSrcFile.getPath()).isEqualTo(SRC_PATH);
        assertThat(unicodeTranslatedSrcFile.getTranslatedSrcCode()).isSameAs(originalSrcCode);
        assertThat(unicodeTranslatedSrcFile.findTranslatedOffset(originalSrcCode.length()))
                .isEqualTo(originalSrcCode.length());
        assertThat(unicodeTranslatedSrcFile.findOriginalOffset(originalSrcCode.length()))
                .isEqualTo(originalSrcCode.length());
    }
}
