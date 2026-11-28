// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.core.optout;

import static io.github.lemon_ant.jharmonizer.core.files_handler.SrcFileCreator.createUnicodeTranslatedSrcFile;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.lemon_ant.jharmonizer.core.translator.spoon.SpoonAstModel;
import io.github.lemon_ant.jharmonizer.core.translator.spoon.SpoonParser;
import java.nio.file.Path;
import lombok.NonNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import spoon.reflect.declaration.CtCompilationUnit;
import spoon.reflect.declaration.CtType;

class JHarmonizerOptOutResolverTest {

    @Test
    void getSortingSkippedTypes_nestedSortOffWithinSortOffParent_skipOnlyParentType() {
        // Given
        String originalSrcCode = """
            class Sample {
                // @jharmonizer:sort-off
                class Outer {
                    // @jharmonizer:sort-off
                    class Inner {}
                }
            }
            """;

        // When
        SpoonAstModel spoonAstModel =
                SpoonParser.parseJavaSrcFile(createUnicodeTranslatedSrcFile(Path.of("Sample.java"), originalSrcCode));
        CtType<?> outerType = spoonAstModel.getCompilationUnit().getDeclaredTypes().getFirst().getNestedTypes().stream()
                .findFirst()
                .orElseThrow();
        CtType<?> innerType = outerType.getNestedTypes().stream().findFirst().orElseThrow();

        // Then
        assertThat(spoonAstModel.getOptOuts().getSortingSkippedTypes())
                .contains(outerType)
                .doesNotContain(innerType);
        assertThat(spoonAstModel.getOptOuts().findTypeOptOutMode(innerType)).isEmpty();
    }

    @Test
    void parseJavaSrcResource_blockDirectiveWithLeadingNewline_resolveFileSortOff() {
        // Given
        String originalSrcCode = """
            package demo;

            /*
               @jharmonizer:sort-off
            */
            import java.util.List;
            import java.util.ArrayList;

            class Sample {}
            """;

        // When
        SpoonAstModel spoonAstModel =
                SpoonParser.parseJavaSrcFile(createUnicodeTranslatedSrcFile(Path.of("Sample.java"), originalSrcCode));

        // Then
        assertThat(spoonAstModel.getOptOuts().getFileOptOutMode()).contains(JHarmonizerOptOutMode.SORTING_OFF);
    }

    @ParameterizedTest
    @CsvSource({
        "// \\u0040jharmonizer:sort-off, 1",
        "// \\u005cu0040jharmonizer:sort-off, 0",
        "// some text @jharmonizer:fully-off, 0",
        "/** @jharmonizer:fully-off */, 0",
        "// @jharmonizer:unknown, 0"
    })
    void parseJavaSrcResource_commentBeforeNestedType_skipsTypesWithApplicableDirectives(
            String comment, int expectedSkippedTypes) {
        // Given / When
        String originalSrcCode = "class Sample {\n%s\nclass Nested {}\n}".formatted(comment);
        SpoonAstModel model =
                SpoonParser.parseJavaSrcFile(createUnicodeTranslatedSrcFile(Path.of("Sample.java"), originalSrcCode));

        // Then
        assertThat(model.getOptOuts().getSortingSkippedTypes()).hasSize(expectedSkippedTypes);
    }

    @Test
    void parseJavaSrcResource_commentOnlyFullyOff_resolveFileFullyOff() {
        // Given
        String originalSrcCode = """
            // @jharmonizer:fully-off
                // Intentionally comment-only source.
            /*    No package, imports, module, or type declarations.    */
            """;

        // When
        SpoonAstModel spoonAstModel = SpoonParser.parseJavaSrcFile(
                createUnicodeTranslatedSrcFile(Path.of("CommentOnly.java"), originalSrcCode));

        // Then
        assertThat(spoonAstModel.getOptOuts().getFileOptOutMode()).contains(JHarmonizerOptOutMode.FULLY_OFF);
    }

    @Test
    void parseJavaSrcResource_commentOnlyIndentedLineDirectiveFullyOff_resolveFileFullyOff() {
        // Given
        String originalSrcCode = """
            //     @jharmonizer:fully-off
            // Comment-only fixture with indented token after line-comment prefix.
            /*    Keeps intentionally odd spacing to validate tolerant parsing.    */
            """;

        // When
        SpoonAstModel spoonAstModel = SpoonParser.parseJavaSrcFile(
                createUnicodeTranslatedSrcFile(Path.of("CommentOnly.java"), originalSrcCode));

        // Then
        assertThat(spoonAstModel.getOptOuts().getFileOptOutMode()).contains(JHarmonizerOptOutMode.FULLY_OFF);
    }

    @Test
    void parseJavaSrcResource_commentSpellingInsidePackageAnnotation_doesNotDisableSorting() {
        // Given / When
        String originalSrcCode = "@Deprecated(since = \"/* @jharmonizer:fully-off */\") package demo;";
        SpoonAstModel model = SpoonParser.parseJavaSrcFile(
                createUnicodeTranslatedSrcFile(Path.of("package-info.java"), originalSrcCode));

        // Then
        assertThat(model.getOptOuts().getFileOptOutMode()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "\\u002f\\u002f \\u0040jharmonizer:fully-off\\u000amodule demo.module {}",
                "module demo.module { \\u002f\\u002f \\u0040jharmonizer:fully-off\\u000a}"
            })
    void parseJavaSrcResource_escapedCommentBeforeOrInsideModule_resolvesFileOptOut(@NonNull String originalSrcCode) {
        // Given / When
        SpoonAstModel model = SpoonParser.parseJavaSrcFile(
                createUnicodeTranslatedSrcFile(Path.of("module-info.java"), originalSrcCode));

        // Then
        assertThat(model.getOptOuts().getFileOptOutMode()).contains(JHarmonizerOptOutMode.FULLY_OFF);
    }

    @Test
    void parseJavaSrcResource_fileOptOutBeforePackage_resolveFileOptOutOff() {
        // Given
        String originalSrcCode = """
            // @jharmonizer:fully-off
            package demo;

            class Sample {}
            """;

        // When
        SpoonAstModel spoonAstModel =
                SpoonParser.parseJavaSrcFile(createUnicodeTranslatedSrcFile(Path.of("Sample.java"), originalSrcCode));

        // Then
        assertThat(spoonAstModel.getOptOuts().getFileOptOutMode()).contains(JHarmonizerOptOutMode.FULLY_OFF);
    }

    @Test
    void parseJavaSrcResource_fileOptOutBetweenPackageAndImport_resolveFileSortOffOptOut() {
        // Given
        String originalSrcCode = """
            package demo;

            /* @jharmonizer:sort-off */
            import java.util.List;

            class Sample {}
            """;

        // When
        SpoonAstModel spoonAstModel =
                SpoonParser.parseJavaSrcFile(createUnicodeTranslatedSrcFile(Path.of("Sample.java"), originalSrcCode));

        // Then
        assertThat(spoonAstModel.getOptOuts().getFileOptOutMode()).contains(JHarmonizerOptOutMode.SORTING_OFF);
    }

    @Test
    void parseJavaSrcResource_legacyOffAlias_ignoreInvalidOptOut() {
        // Given
        String originalSrcCode = """
            // @jharmonizer:off
            class Sample {}
            """;

        // When
        SpoonAstModel spoonAstModel =
                SpoonParser.parseJavaSrcFile(createUnicodeTranslatedSrcFile(Path.of("Sample.java"), originalSrcCode));

        // Then
        assertThat(spoonAstModel.getOptOuts().isEmpty()).isTrue();
    }

    @Test
    void parseJavaSrcResource_memberOptOutBeforeField_ignoreInvalidOptOut() {
        // Given
        String originalSrcCode = """
            package demo;

            class Sample {
                // @jharmonizer:fully-off
                int value;
            }
            """;

        // When
        SpoonAstModel spoonAstModel =
                SpoonParser.parseJavaSrcFile(createUnicodeTranslatedSrcFile(Path.of("Sample.java"), originalSrcCode));

        // Then
        assertThat(spoonAstModel.getOptOuts().isEmpty()).isTrue();
    }

    @Test
    void parseJavaSrcResource_mixedCaseOptOutToken_resolveIgnoringCase() {
        // Given
        String originalSrcCode = """
            // @JHarmonizer:SoRt-OfF
            class Sample {}
            """;

        // When
        SpoonAstModel spoonAstModel =
                SpoonParser.parseJavaSrcFile(createUnicodeTranslatedSrcFile(Path.of("Sample.java"), originalSrcCode));

        // Then
        assertThat(spoonAstModel.getOptOuts().getFileOptOutMode()).contains(JHarmonizerOptOutMode.SORTING_OFF);
    }

    @Test
    void parseJavaSrcResource_moduleInfoFullyOffThenSortOff_resolveFileFullyOff() {
        // Given
        String originalSrcCode = """
            // @jharmonizer:fully-off
            // @jharmonizer:sort-off
            @Deprecated
            module demo.module {
                requires java.base;
            }
            """;

        // When
        SpoonAstModel spoonAstModel = SpoonParser.parseJavaSrcFile(
                createUnicodeTranslatedSrcFile(Path.of("module-info.java"), originalSrcCode));

        // Then
        assertThat(spoonAstModel.getOptOuts().getFileOptOutMode()).contains(JHarmonizerOptOutMode.FULLY_OFF);
    }

    @Test
    void parseJavaSrcResource_packageInfoFullyOffBeforeJavadoc_resolveFileOptOutOff() {
        // Given
        String originalSrcCode = """
            // @jharmonizer:fully-off
            /**
             * Package docs.
             */
            @Deprecated
            package demo;
            """;

        // When
        SpoonAstModel spoonAstModel = SpoonParser.parseJavaSrcFile(
                createUnicodeTranslatedSrcFile(Path.of("package-info.java"), originalSrcCode));

        // Then
        assertThat(spoonAstModel.getOptOuts().getFileOptOutMode()).contains(JHarmonizerOptOutMode.FULLY_OFF);
    }

    @Test
    void parseJavaSrcResource_packageInfoFullyOffThenSortOff_resolveFileFullyOff() {
        // Given
        String originalSrcCode = """
            // @jharmonizer:fully-off
            // @jharmonizer:sort-off
            /**
             * Package docs.
             */
            @Deprecated
            package demo;
            """;

        // When
        SpoonAstModel spoonAstModel = SpoonParser.parseJavaSrcFile(
                createUnicodeTranslatedSrcFile(Path.of("package-info.java"), originalSrcCode));

        // Then
        assertThat(spoonAstModel.getOptOuts().getFileOptOutMode()).contains(JHarmonizerOptOutMode.FULLY_OFF);
    }

    @Test
    void parseJavaSrcResource_typeOptOutBeforeAnnotatedTopLevelType_resolveTypeOptOut() {
        // Given
        String originalSrcCode = """
            package demo;

            // @jharmonizer:fully-off
            @Deprecated
            class Sample {}
            """;

        // When
        SpoonAstModel spoonAstModel =
                SpoonParser.parseJavaSrcFile(createUnicodeTranslatedSrcFile(Path.of("Sample.java"), originalSrcCode));
        CtType<?> sampleType =
                spoonAstModel.getCompilationUnit().getDeclaredTypes().getFirst();

        // Then
        assertThat(spoonAstModel.getOptOuts().findTypeOptOutMode(sampleType)).contains(JHarmonizerOptOutMode.FULLY_OFF);
    }

    @Test
    void parseJavaSrcResource_typeOptOutBeforeNestedType_resolveNestedTypeOptOut() {
        // Given
        String originalSrcCode = """
            package demo;

            class Outer {
                /* @jharmonizer:sort-off */
                class Inner {}
            }
            """;

        // When
        SpoonAstModel spoonAstModel =
                SpoonParser.parseJavaSrcFile(createUnicodeTranslatedSrcFile(Path.of("Outer.java"), originalSrcCode));
        CtCompilationUnit compilationUnit = spoonAstModel.getCompilationUnit();
        CtType<?> outerType = compilationUnit.getDeclaredTypes().getFirst();
        CtType<?> nestedType = outerType.getNestedTypes().stream().findFirst().orElseThrow();

        // Then
        assertThat(spoonAstModel.getOptOuts().findTypeOptOutMode(nestedType))
                .contains(JHarmonizerOptOutMode.SORTING_OFF);
    }

    @Test
    void parseJavaSrcResource_unsupportedOptOutToken_ignoreInvalidOptOut() {
        // Given
        String originalSrcCode = """
            package demo;

            // @jharmonizer:format-off
            class Sample {}
            """;

        // When
        SpoonAstModel spoonAstModel =
                SpoonParser.parseJavaSrcFile(createUnicodeTranslatedSrcFile(Path.of("Sample.java"), originalSrcCode));

        // Then
        assertThat(spoonAstModel.getOptOuts().isEmpty()).isTrue();
    }

    @Test
    void resolveFileOptOutMode_sortOffThenFullyOff_resolvesFullyOff() {
        // Given
        String originalSrcCode = """
            // @jharmonizer:sort-off
            // @jharmonizer:fully-off
            class Sample {}
            """;

        // When
        SpoonAstModel spoonAstModel =
                SpoonParser.parseJavaSrcFile(createUnicodeTranslatedSrcFile(Path.of("Sample.java"), originalSrcCode));

        // Then
        assertThat(spoonAstModel.getOptOuts().getFileOptOutMode()).contains(JHarmonizerOptOutMode.FULLY_OFF);
    }

    @Test
    void resolveTypeOptOutMode_sortOffThenFullyOff_resolvesFullyOff() {
        // Given
        String originalSrcCode = """
            class Sample {
                // @jharmonizer:sort-off
                // @jharmonizer:fully-off
                class Nested {}
            }
            """;

        // When
        SpoonAstModel spoonAstModel =
                SpoonParser.parseJavaSrcFile(createUnicodeTranslatedSrcFile(Path.of("Sample.java"), originalSrcCode));
        CtType<?> nestedType =
                spoonAstModel.getCompilationUnit().getDeclaredTypes().getFirst().getNestedTypes().stream()
                        .findFirst()
                        .orElseThrow();

        // Then
        assertThat(spoonAstModel.getOptOuts().findTypeOptOutMode(nestedType)).contains(JHarmonizerOptOutMode.FULLY_OFF);
    }
}
