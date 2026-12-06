// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.core.optout;

import static io.github.lemon_ant.jharmonizer.core.files_handler.SrcFileCreator.createUnicodeTranslatedSrcFile;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.lemon_ant.jharmonizer.core.optout.JHarmonizerOptOutCommentUtilities.SrcComment;
import io.github.lemon_ant.jharmonizer.core.preprocessor.UnicodeTranslatedSrcFile;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import lombok.NonNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class JHarmonizerOptOutCommentUtilitiesTest {
    private final UnicodeTranslatedSrcFile unicodeTranslatedSrcFile =
            createUnicodeTranslatedSrcFile(Path.of("A.java"), "class A {}");

    @Test
    void collectAllSrcComments_commentsBeforeAndInsideType_returnsBothInSourceOrder() {
        // Given
        UnicodeTranslatedSrcFile commentedUnicodeTranslatedSrcFile =
                createUnicodeTranslatedSrcFile(Path.of("A.java"), "// line comment\nclass A { /* block comment */ }");

        // When
        List<SrcComment> comments =
                JHarmonizerOptOutCommentUtilities.collectAllSrcComments(commentedUnicodeTranslatedSrcFile);

        // Then
        assertThat(comments).hasSize(2);
        assertThat(comments.get(0).getTranslatedComment()).isEqualTo("// line comment");
        assertThat(comments.get(1).getTranslatedComment()).isEqualTo("/* block comment */");
    }

    @Test
    void collectAllSrcComments_emptySource_returnsEmptyList() {
        // Given
        UnicodeTranslatedSrcFile emptyUnicodeTranslatedSrcFile =
                createUnicodeTranslatedSrcFile(Path.of("Empty.java"), "");

        // When
        List<SrcComment> comments =
                JHarmonizerOptOutCommentUtilities.collectAllSrcComments(emptyUnicodeTranslatedSrcFile);

        // Then
        assertThat(comments).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"//\\u005c", "class A { //\\u005c\\u000aint i; }"})
    void collectAllSrcComments_escapeProducesBackslash_readsThroughLineEnd(@NonNull String originalSrcCode) {
        // Given
        UnicodeTranslatedSrcFile commentedUnicodeTranslatedSrcFile =
                createUnicodeTranslatedSrcFile(Path.of("A.java"), originalSrcCode);

        // When
        List<SrcComment> comments =
                JHarmonizerOptOutCommentUtilities.collectAllSrcComments(commentedUnicodeTranslatedSrcFile);

        // Then
        assertThat(comments).extracting(SrcComment::getTranslatedComment).containsExactly("//\\");
    }

    @Test
    void formatOriginalSrcPathWithLineAndColumn_offsetAfterUnicodeEscape_countsOriginalSpelling() {
        // Given
        String originalSrcCode = "class Sample {\n    int \\u0061;\n}";
        UnicodeTranslatedSrcFile sampleUnicodeTranslatedSrcFile =
                createUnicodeTranslatedSrcFile(Path.of("Sample.java"), originalSrcCode);
        int originalSemicolonOffset = originalSrcCode.indexOf(';');

        // When
        String formattedOriginalSrcCoordinates =
                JHarmonizerOptOutCommentUtilities.formatOriginalSrcPathWithLineAndColumn(
                        sampleUnicodeTranslatedSrcFile, originalSemicolonOffset);

        // Then
        assertThat(formattedOriginalSrcCoordinates).isEqualTo("Sample.java:2:15");
    }

    @Test
    void formatOriginalSrcPathWithLineAndColumn_offsetZero_returnsLine1Column1() {
        // When
        String formattedOriginalSrcCoordinates =
                JHarmonizerOptOutCommentUtilities.formatOriginalSrcPathWithLineAndColumn(unicodeTranslatedSrcFile, 0);

        // Then
        assertThat(formattedOriginalSrcCoordinates).isEqualTo("A.java:1:1");
    }

    @Test
    void parseFileScopeOptOutMode_directiveNotAtStart_returnsEmpty() {
        // When
        Optional<JHarmonizerOptOutMode> result = JHarmonizerOptOutCommentUtilities.parseFileScopeOptOutMode(
                "// some text @jharmonizer:fully-off", 0, unicodeTranslatedSrcFile);

        // Then
        assertThat(result).isEmpty();
    }

    @Test
    void parseFileScopeOptOutMode_fullyOffLineComment_returnsFullyOffMode() {
        // When
        Optional<JHarmonizerOptOutMode> result = JHarmonizerOptOutCommentUtilities.parseFileScopeOptOutMode(
                "// @jharmonizer:fully-off", 0, unicodeTranslatedSrcFile);

        // Then
        assertThat(result).contains(JHarmonizerOptOutMode.FULLY_OFF);
    }

    @Test
    void parseFileScopeOptOutMode_javadocComment_returnsEmpty() {
        // When
        Optional<JHarmonizerOptOutMode> result = JHarmonizerOptOutCommentUtilities.parseFileScopeOptOutMode(
                "/** @jharmonizer:fully-off */", 0, unicodeTranslatedSrcFile);

        // Then
        assertThat(result).isEmpty();
    }

    @Test
    void parseFileScopeOptOutMode_noDirectiveComment_returnsEmpty() {
        // When
        Optional<JHarmonizerOptOutMode> result = JHarmonizerOptOutCommentUtilities.parseFileScopeOptOutMode(
                "// normal comment", 0, unicodeTranslatedSrcFile);

        // Then
        assertThat(result).isEmpty();
    }

    @Test
    void parseFileScopeOptOutMode_sortOffBlockComment_returnsSortingOffMode() {
        // When
        Optional<JHarmonizerOptOutMode> result = JHarmonizerOptOutCommentUtilities.parseFileScopeOptOutMode(
                "/* @jharmonizer:sort-off */", 0, unicodeTranslatedSrcFile);

        // Then
        assertThat(result).contains(JHarmonizerOptOutMode.SORTING_OFF);
    }

    @Test
    void parseFileScopeOptOutMode_unknownToken_returnsEmpty() {
        // When
        Optional<JHarmonizerOptOutMode> result = JHarmonizerOptOutCommentUtilities.parseFileScopeOptOutMode(
                "// @jharmonizer:unknown-mode", 0, unicodeTranslatedSrcFile);

        // Then
        assertThat(result).isEmpty();
    }
}
