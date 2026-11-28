// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.core.flow;

import static io.github.lemon_ant.jharmonizer.core.files_handler.SrcFileCreator.createSrcFile;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.lemon_ant.jharmonizer.core.config.ConfigurationManager;
import io.github.lemon_ant.jharmonizer.core.config.compiled.CompiledConfig;
import io.github.lemon_ant.jharmonizer.core.files_handler.OriginalSrcFile;
import io.github.lemon_ant.jharmonizer.core.formatter.Formatter;
import io.github.lemon_ant.jharmonizer.core.sorter.Sorter;
import io.github.lemon_ant.jharmonizer.core.translator.spoon.PrinterConfig;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import lombok.NonNull;
import org.junit.jupiter.api.Test;

class CheckAllFlowIntegrationTest {
    private static final CheckAllFlow FLOW = createFlow();

    @Test
    void isSuccessful_hasModifications_returnsFalse() {
        // When / Then
        assertThat(FLOW.isSuccessful(true)).isFalse();
    }

    @Test
    void isSuccessful_noModifications_returnsTrue() {
        // When / Then
        assertThat(FLOW.isSuccessful(false)).isTrue();
    }

    @Test
    void processStream_alreadyFormattedAndOrdered_returnsCheckedResult() {
        // Given
        OriginalSrcFile originalSrcFile =
                createSrcFile("class A {\n    void a() {}\n\n    void b() {}\n}\n", Path.of("A.java"));

        // When
        FileProcessingResult fileProcessingResult =
                FLOW.processStream(Stream.of(originalSrcFile)).findFirst().orElseThrow();

        // Then
        assertThat(fileProcessingResult.getFileProcessingStatus()).isEqualTo(FileProcessingStatus.CHECKED);
        assertThat(fileProcessingResult.getDiff()).isEmpty();
        assertThat(fileProcessingResult.getMemberRelocations()).isEmpty();
    }

    @Test
    void processStream_formattingOnlyViolation_returnsFormattedResult() {
        // Given
        OriginalSrcFile originalSrcFile = createSrcFile("class A{void a(){}}", Path.of("A.java"));

        // When
        FileProcessingResult fileProcessingResult =
                FLOW.processStream(Stream.of(originalSrcFile)).findFirst().orElseThrow();

        // Then
        assertThat(fileProcessingResult.getFileProcessingStatus()).isEqualTo(FileProcessingStatus.FORMATTED);
        assertThat(fileProcessingResult.getDiff()).isNotEmpty();
        assertThat(fileProcessingResult.getMemberRelocations()).isEmpty();
    }

    @Test
    void processStream_malformedUnicodeEscape_reportsFileErrorAndChecksNextFile() {
        // Given
        OriginalSrcFile malformedFile = createSrcFile("// \\u12G4\nclass Broken {}\n", Path.of("Broken.java"));
        OriginalSrcFile validFile = createSrcFile("class Valid {}\n", Path.of("Valid.java"));

        // When
        List<FileProcessingResult> results =
                FLOW.processStream(Stream.of(malformedFile, validFile)).toList();

        // Then
        assertThat(results)
                .extracting(FileProcessingResult::getPath)
                .containsExactly(malformedFile.getPath(), validFile.getPath());
        assertThat(results)
                .extracting(FileProcessingResult::getFileProcessingStatus)
                .containsExactly(FileProcessingStatus.ERROR, FileProcessingStatus.CHECKED);
        assertThat(results.getFirst().getPreprocessingTimeInNanos()).isPositive();
        assertThat(results.getFirst().getParsingStatistic().getParsingTimeInNanos())
                .isZero();
        assertThat(results.getFirst().getFormattingStatistic().getFormattingTimeInNanos())
                .isZero();
        assertThat(results.getLast().getPreprocessingTimeInNanos()).isPositive();
        assertThat(results.getLast().getParsingStatistic().getParsingTimeInNanos())
                .isPositive();
    }

    @Test
    void processStream_membersOutOfOrderAndFormattingViolation_returnsSortingOnlyResult() {
        // Given: file has both sorting and formatting violations
        OriginalSrcFile originalSrcFile = createSrcFile("class A{void b(){}void a(){}}", Path.of("A.java"));

        // When
        FileProcessingResult fileProcessingResult =
                FLOW.processStream(Stream.of(originalSrcFile)).findFirst().orElseThrow();

        // Then
        assertThat(fileProcessingResult.getFileProcessingStatus()).isEqualTo(FileProcessingStatus.REORDERED);
        assertThat(fileProcessingResult.getDiff()).isEmpty();
        assertThat(fileProcessingResult.getMemberRelocations()).isNotEmpty();
    }

    @Test
    void processStream_membersOutOfOrder_returnsReorderedResult() {
        // Given: file is properly formatted but members are out of alphabetical order
        OriginalSrcFile originalSrcFile =
                createSrcFile("class A {\n    void b() {}\n\n    void a() {}\n}\n", Path.of("A.java"));

        // When
        FileProcessingResult fileProcessingResult =
                FLOW.processStream(Stream.of(originalSrcFile)).findFirst().orElseThrow();

        // Then
        assertThat(fileProcessingResult.getFileProcessingStatus()).isEqualTo(FileProcessingStatus.REORDERED);
        assertThat(fileProcessingResult.getDiff()).isEmpty();
        assertThat(fileProcessingResult.getMemberRelocations()).isNotEmpty();
    }

    @Test
    void processStream_multipleFiles_returnsResultsInEncounterOrder() {
        // Given
        OriginalSrcFile cleanFile = createSrcFile("class A {\n    void a() {}\n}\n", Path.of("A.java"));
        OriginalSrcFile dirtyFile = createSrcFile("class B{void b(){}}", Path.of("B.java"));

        // When
        List<FileProcessingResult> fileProcessingResults =
                FLOW.processStream(List.of(cleanFile, dirtyFile).stream()).toList();

        // Then
        assertThat(fileProcessingResults).hasSize(2);
        assertThat(fileProcessingResults.get(0).getFileProcessingStatus()).isEqualTo(FileProcessingStatus.CHECKED);
        assertThat(fileProcessingResults.get(1).getFileProcessingStatus()).isNotEqualTo(FileProcessingStatus.CHECKED);
    }

    @Test
    void processStream_sortingOffOptOut_skipsReorderingAndFormatsSrcCode() {
        // Given
        OriginalSrcFile originalSrcFile = createSrcFile(
                "// @jharmonizer:sort-off\n@SuppressWarnings(\"all\") @Deprecated"
                        + " public class B { public void b() {} public void a() {} }",
                Path.of("B.java"));

        // When
        FileProcessingResult fileProcessingResult =
                FLOW.processStream(Stream.of(originalSrcFile)).findFirst().orElseThrow();

        // Then
        assertThat(fileProcessingResult.getFileProcessingStatus())
                .isIn(FileProcessingStatus.FORMATTED, FileProcessingStatus.CHECKED);
        assertThat(fileProcessingResult.getMemberRelocations()).isEmpty();
        assertThat(fileProcessingResult.getSortingStatistic().getSortingTimeInNanos())
                .isZero();
    }

    @Test
    void processStream_unicodeEscapedFullyOffOptOut_returnsSkippedResult() {
        // Given
        OriginalSrcFile originalSrcFile = createSrcFile(
                "// \\u0040jharmonizer:fully-off\nclass Z { void b() {} void a() {} }\n", Path.of("Z.java"));

        // When
        FileProcessingResult fileProcessingResult =
                FLOW.processStream(Stream.of(originalSrcFile)).findFirst().orElseThrow();

        // Then
        assertThat(fileProcessingResult.getFileProcessingStatus()).isEqualTo(FileProcessingStatus.SKIPPED);
        assertThat(fileProcessingResult.getDiff()).isNull();
        assertThat(fileProcessingResult.getMemberRelocations()).isNull();
    }

    @NonNull
    private static CheckAllFlow createFlow() {
        CompiledConfig compiledConfig = ConfigurationManager.loadDefaultConfig();
        Formatter formatter = new Formatter(
                compiledConfig.getFormatting().getFormatterStyle(),
                compiledConfig.getFormatting().isFixImports());
        Sorter sorter = new Sorter(compiledConfig);
        PrinterConfig printerConfig = new PrinterConfig(
                compiledConfig.getFormatting().isBlankLineAfterTypeHeader(),
                compiledConfig.getFormatting().isBlankLineBeforeComment(),
                compiledConfig.getFormatting().isBlankLineBetweenFields());
        return new CheckAllFlow(formatter, sorter, printerConfig);
    }
}
