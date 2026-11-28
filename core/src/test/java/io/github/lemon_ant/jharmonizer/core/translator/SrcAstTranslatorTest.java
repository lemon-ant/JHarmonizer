// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.core.translator;

import static io.github.lemon_ant.jharmonizer.core.files_handler.SrcFileCreator.createUnicodeTranslatedSrcFile;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.lemon_ant.jharmonizer.core.optout.OptOutFormattingRangeResolver;
import io.github.lemon_ant.jharmonizer.core.preprocessor.UnicodeTranslatedSrcFile;
import io.github.lemon_ant.jharmonizer.core.translator.spoon.PrinterConfig;
import io.github.lemon_ant.jharmonizer.core.translator.spoon.SpoonAstModel;
import io.github.lemon_ant.jharmonizer.core.translator.spoon.SpoonPrintingInput;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SrcAstTranslatorTest {
    private static final PrinterConfig DEFAULT_PRINTER_CONFIG = new PrinterConfig(true, true, false);

    @Test
    void parse_preprocessedFile_retainsSourceAndMeasuresOriginalSpelling() {
        // Given
        String originalSrcCode = "class TestClass { int val\\u0075e = 42; }";
        UnicodeTranslatedSrcFile unicodeTranslatedSrcFile =
                createUnicodeTranslatedSrcFile(Path.of("TestClass.java"), originalSrcCode);

        // When
        ParsingResult result = SrcAstTranslator.parse(unicodeTranslatedSrcFile);

        // Then
        assertThat(result.getSpoonAstModel().getUnicodeTranslatedSrcFile()).isSameAs(unicodeTranslatedSrcFile);
        assertThat(result.getParsingStatistic().getOriginalSrcCodeLength()).isEqualTo(originalSrcCode.length());
        assertThat(result.getParsingStatistic().getParsingTimeInNanos()).isGreaterThan(0);
        assertThat(result.getParsingStatistic().getParsedRootTypesCount()).isEqualTo(1);
        assertThat(result.getParsingStatistic().getParsedTypesTotalCount()).isEqualTo(1);
        assertThat(result.getParsingStatistic().getParsedMembersCount()).isGreaterThanOrEqualTo(1);
    }

    @Test
    void serialize_sortOffAndFullyOffTypes_returnFormattingSkippedRangesOnlyForFullyOffTypes() {
        // Given
        String sortOffFragment = """
            // @jharmonizer:sort-off
            class Beta{int z;  int a;}
            """;
        String fullyOffFragment = """
            // @jharmonizer:fully-off
            class Gamma{int y;  int x;}
            """;
        String originalSrcCode = """
            class Alpha {}

            %s

            %s
            """.formatted(sortOffFragment.stripTrailing(), fullyOffFragment.stripTrailing());
        UnicodeTranslatedSrcFile unicodeTranslatedSrcFile =
                createUnicodeTranslatedSrcFile(Path.of("Sample.java"), originalSrcCode);
        SpoonAstModel spoonAstModel =
                SrcAstTranslator.parse(unicodeTranslatedSrcFile).getSpoonAstModel();
        SpoonPrintingInput printingInput = new SpoonPrintingInput(spoonAstModel, Map.of());

        // When
        SerializationResult result = SrcAstTranslator.serialize(printingInput, DEFAULT_PRINTER_CONFIG);
        List<SrcCharacterRange> formattingSkippedRanges = OptOutFormattingRangeResolver.resolveFormattingSkippedRanges(
                spoonAstModel.getOptOuts(), result.getSerializedSrcWithSkippedTypeRanges());
        String serializedSrcCode =
                result.getSerializedSrcWithSkippedTypeRanges().getSerializedSrcCode();

        // Then
        assertThat(serializedSrcCode).contains(sortOffFragment).contains(fullyOffFragment);
        assertThat(formattingSkippedRanges)
                .singleElement()
                .satisfies(range -> assertThat(
                                serializedSrcCode.substring(range.getStartInclusive(), range.getEndExclusive()))
                        .isEqualTo(fullyOffFragment));
    }

    @Test
    void serialize_validSpoonAstModel_returnSerializedCode() {
        // Given: simple source code
        String originalSrcCode = "class Demo { void m() {} }";
        UnicodeTranslatedSrcFile unicodeTranslatedSrcFile =
                createUnicodeTranslatedSrcFile(Path.of("Demo.java"), originalSrcCode);
        SpoonAstModel model = SrcAstTranslator.parse(unicodeTranslatedSrcFile).getSpoonAstModel();
        SpoonPrintingInput printingInput = new SpoonPrintingInput(model, Map.of());

        // When
        SerializationResult result = SrcAstTranslator.serialize(printingInput, DEFAULT_PRINTER_CONFIG);

        // Then
        assertThat(result).isNotNull();
        assertThat(result.getSerializedSrcWithSkippedTypeRanges().getSerializedSrcCode())
                .contains("class Demo");
        assertThat(result.getSerializationStatistic().getSerializedCodeLength()).isGreaterThan(0);
        assertThat(result.getSerializationStatistic().getProcessingTimeInNanos())
                .isGreaterThan(0);
    }

    @Test
    void serializedSrcWithSkippedTypeRanges_mutableInputMap_returnsUnmodifiableMap() {
        // Given
        String originalSrcCode = "class Gamma {}";
        UnicodeTranslatedSrcFile unicodeTranslatedSrcFile =
                createUnicodeTranslatedSrcFile(Path.of("Gamma.java"), originalSrcCode);
        SpoonAstModel spoonAstModel =
                SrcAstTranslator.parse(unicodeTranslatedSrcFile).getSpoonAstModel();
        SerializedSrcWithSkippedTypeRanges serializedSrcWithSkippedTypeRanges = new SerializedSrcWithSkippedTypeRanges(
                originalSrcCode,
                new HashMap<>(Map.of(
                        spoonAstModel.getMainType().orElseThrow(),
                        new SrcCharacterRange(0, originalSrcCode.length()))));

        // When
        Map<?, ?> sortingSkippedTypeRanges = serializedSrcWithSkippedTypeRanges.getSortingSkippedTypeRanges();

        // Then
        assertThat(sortingSkippedTypeRanges).hasSize(1);
        assertThatThrownBy(sortingSkippedTypeRanges::clear).isInstanceOf(UnsupportedOperationException.class);
    }
}
