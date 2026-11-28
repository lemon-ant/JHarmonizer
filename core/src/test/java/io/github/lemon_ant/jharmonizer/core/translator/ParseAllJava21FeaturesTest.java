// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.core.translator;

import static io.github.lemon_ant.jharmonizer.core.files_handler.SrcFileCreator.createUnicodeTranslatedSrcFile;
import static io.github.lemon_ant.jharmonizer.core.testutils.TestCaseResourceUtils.TEST_CASES_DIR;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Percentage.withPercentage;

import io.github.lemon_ant.jharmonizer.core.preprocessor.UnicodeTranslatedSrcFile;
import io.github.lemon_ant.jharmonizer.core.testutils.TestCaseResourceUtils;
import io.github.lemon_ant.jharmonizer.core.translator.spoon.PrinterConfig;
import io.github.lemon_ant.jharmonizer.core.translator.spoon.SpoonAstModel;
import io.github.lemon_ant.jharmonizer.core.translator.spoon.SpoonParser;
import io.github.lemon_ant.jharmonizer.core.translator.spoon.SpoonPrintingInput;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ParseAllJava21FeaturesTest {
    private static final PrinterConfig DEFAULT_PRINTER_CONFIG = new PrinterConfig(true, true, false);
    private static final int ORIGINAL_SOURCE_CODE_LENGTH = 10053;
    private static final String SAMPLE_ALL_JAVA21_RESOURCE_PATH =
            "/" + TEST_CASES_DIR + "/core/e2e/reorder/47-java21-default-ordering/input/SampleAllJava21FeaturesList.java";
    private static final String SAMPLE_ALL_JAVA21_ORIGINAL_SRC_CODE =
            TestCaseResourceUtils.readClasspathResourceAsString(SAMPLE_ALL_JAVA21_RESOURCE_PATH);
    private static final Path SAMPLE_ALL_JAVA21_PSEUDO_SOURCE_PATH = Path.of("SampleAllJava21FeaturesList.java");

    @Test
    void parseSrcFile_validSampleAllJava21FeaturesList_returnExpectedParsingResult() {
        // Given
        UnicodeTranslatedSrcFile unicodeTranslatedSrcFile = createUnicodeTranslatedSrcFile(
                SAMPLE_ALL_JAVA21_PSEUDO_SOURCE_PATH, SAMPLE_ALL_JAVA21_ORIGINAL_SRC_CODE);

        // When
        ParsingResult parsingResult = SrcAstTranslator.parse(unicodeTranslatedSrcFile);
        ParsingStatistic parsingStatistic = parsingResult.getParsingStatistic();

        // Then
        assertThat(parsingResult).isNotNull();
        assertThat(parsingResult.getSpoonAstModel()).isNotNull();
        SpoonAstModel spoonAstModel = parsingResult.getSpoonAstModel();
        assertThat(spoonAstModel.getMainType()).isNotNull();
        assertThat(spoonAstModel.getCompilationUnit()).isNotNull();
        assertThat(parsingStatistic).isNotNull();
        assertThat(parsingStatistic.getOriginalSrcCodeLength())
                .isCloseTo(ORIGINAL_SOURCE_CODE_LENGTH, withPercentage(10));
        assertThat(parsingStatistic.getParsedRootTypesCount()).isEqualTo(8);
        assertThat(parsingStatistic.getParsedTypesTotalCount()).isEqualTo(19);
        assertThat(parsingStatistic.getParsedMembersCount()).isEqualTo(129);
        assertThat(parsingStatistic.getParsingTimeInNanos()).isPositive();
    }

    @Test
    void serialize_validSpoonASTModelWithAllJava21Features_returnExpectedSrcCode() {
        // Given
        SpoonAstModel spoonASTModel = SpoonParser.parseJavaSrcFile(createUnicodeTranslatedSrcFile(
                SAMPLE_ALL_JAVA21_PSEUDO_SOURCE_PATH, SAMPLE_ALL_JAVA21_ORIGINAL_SRC_CODE));
        SpoonPrintingInput printingInput = new SpoonPrintingInput(spoonASTModel, Map.of());

        // When
        SerializationResult serializationResult = SrcAstTranslator.serialize(printingInput, DEFAULT_PRINTER_CONFIG);

        // Then
        assertThat(serializationResult).isNotNull();
        assertThat(serializationResult.getSerializedSrcWithSkippedTypeRanges().getSerializedSrcCode())
                .contains("SampleAllJava21FeaturesList");
        assertThat(serializationResult.getSerializationStatistic()).isNotNull();
        SerializationStatistic serializationStatistic = serializationResult.getSerializationStatistic();
        // Use withPercentage because the serializer may add or remove a few line separators.
        assertThat(serializationStatistic.getSerializedCodeLength())
                .isCloseTo(ORIGINAL_SOURCE_CODE_LENGTH, withPercentage(10));
        assertThat(serializationStatistic.getProcessingTimeInNanos()).isPositive();
    }
}
