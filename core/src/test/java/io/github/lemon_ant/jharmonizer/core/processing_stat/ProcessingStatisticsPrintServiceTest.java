// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.core.processing_stat;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.lemon_ant.jharmonizer.core.flow.FileProcessingResultCreator;
import io.github.lemon_ant.jharmonizer.core.flow.FileProcessingStatus;
import io.github.lemon_ant.jharmonizer.core.processing_stat.FlowProcessingStats.AggregatedProcessingStatistic;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.experimental.UtilityClass;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;

class ProcessingStatisticsPrintServiceTest {

    @Test
    void renderMinimal_withErrors_includesErrorCount() {
        // Given
        AggregatedProcessingStatistic stats = AggregatedProcessingStatistic.builder()
                .fileCount(3)
                .totalSizeInBytes(0)
                .filesWithUnexpectedErrors(List.of(Path.of("Broken.java"), Path.of("Also.java")))
                .stopTriggerPaths(List.of())
                .statusCounts(Map.of())
                .build();

        // When
        String report = ProcessingStatisticsPrintService.renderMinimal(stats);

        // Then
        assertThat(report).contains("2 unexpected error(s)");
    }

    @Test
    void renderMinimal_withNoErrors_returnsCompactSummaryLine() {
        // Given
        AggregatedProcessingStatistic stats = AggregatedProcessingStatistic.builder()
                .fileCount(7)
                .totalSizeInBytes(12_345)
                .wallClockTimeNanos(1_234_000_000L)
                .filesWithUnexpectedErrors(List.of())
                .stopTriggerPaths(List.of())
                .statusCounts(Map.of())
                .build();

        // When
        String report = ProcessingStatisticsPrintService.renderMinimal(stats);

        // Then
        assertThat(report).contains("7 file(s)").contains("wall-clock").doesNotContain("unexpected error");
    }

    @Test
    void render_distinctPhaseDurations_showsTimeAndShareForEachPhase() {
        // Given
        AggregatedProcessingStatistic stats = AggregatedProcessingStatistic.builder()
                .fileCount(1)
                .totalProcessingTimeNanos(3_000_000_000L)
                .totalPreprocessingTimeNanos(500_000_000L)
                .totalParsingTimeNanos(1_200_000_000L)
                .totalSortingTimeNanos(700_000_000L)
                .totalSerializationTimeNanos(200_000_000L)
                .totalFormattingTimeNanos(400_000_000L)
                .filesWithUnexpectedErrors(List.of())
                .stopTriggerPaths(List.of())
                .statusCounts(Map.of())
                .build();

        // When
        String report = ProcessingStatisticsPrintService.render(stats);

        // Then
        assertThat(report)
                .containsIgnoringWhitespaces(
                        Constants.PREPROCESSING_TIME_SHARE + " | 0.500 s (16.67%) |",
                        Constants.PARSING_TIME_SHARE + " | 1.200 s (40.00%) |",
                        Constants.SORTING_TIME_SHARE + " | 0.700 s (23.33%) |",
                        Constants.SERIALIZATION_TIME_SHARE + " | 0.200 s (6.67%) |",
                        Constants.FORMATTING_TIME_SHARE + " | 0.400 s (13.33%) |");
    }

    @Test
    void render_longValues_keepsPseudoTableHeaderAligned() {
        // Given
        Path longPath = Path.of(
                "very-long-module-name",
                "deeply",
                "nested",
                "feature",
                "InternalToolForVeryLongStatisticsOutputVerification.java");
        AggregatedProcessingStatistic stats = AggregatedProcessingStatistic.builder()
                .fileCount(1)
                .totalSizeInBytes(123_456)
                .totalProcessingTimeNanos(1_234_567_890L)
                .totalParsingTimeNanos(456_000_000L)
                .totalSortingTimeNanos(400_000_000L)
                .totalSerializationTimeNanos(78_000_000L)
                .totalFormattingTimeNanos(300_000_000L)
                .filesWithUnexpectedErrors(List.of(longPath))
                .stopTriggerPaths(List.of())
                .statusCounts(Map.of())
                .build();

        // When
        String report = ProcessingStatisticsPrintService.render(stats);

        // Then
        assertThat(report)
                .contains(Constants.FILES_WITH_UNEXPECTED_ERRORS, Constants.MIN_SIZE)
                .doesNotEndWith("=");
    }

    @Test
    @ResourceLock(Resources.LOCALE)
    void render_polishLocaleSet_usesRootFormattedCount() {
        // Given
        Locale defaultLocale = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("pl-PL"));
            AggregatedProcessingStatistic stats = AggregatedProcessingStatistic.builder()
                    .fileCount(1_234)
                    .totalSizeInBytes(0)
                    .totalProcessingTimeNanos(0)
                    .totalParsingTimeNanos(0)
                    .totalSortingTimeNanos(0)
                    .totalSerializationTimeNanos(0)
                    .totalFormattingTimeNanos(0)
                    .filesWithUnexpectedErrors(List.of())
                    .stopTriggerPaths(List.of())
                    .statusCounts(Map.of())
                    .build();

            // When
            String report = ProcessingStatisticsPrintService.render(stats);

            // Then
            assertThat(report).contains("1,234");
        } finally {
            Locale.setDefault(defaultLocale);
        }
    }

    @Test
    void render_withSmallestAndLargestFiles_includesSizeBoundarySection() {
        // Given
        FileProcessingStatistic smallestFile = FileProcessingStatistic.convert(FileProcessingResultCreator.createResult(
                FileProcessingStatus.CHECKED, Path.of("Small.java"), 10, false));
        FileProcessingStatistic largestFile = FileProcessingStatistic.convert(FileProcessingResultCreator.createResult(
                FileProcessingStatus.CHECKED, Path.of("Large.java"), 500, false));
        AggregatedProcessingStatistic stats = AggregatedProcessingStatistic.builder()
                .fileCount(2)
                .totalSizeInBytes(510)
                .totalProcessingTimeNanos(0)
                .totalParsingTimeNanos(0)
                .totalSortingTimeNanos(0)
                .totalSerializationTimeNanos(0)
                .totalFormattingTimeNanos(0)
                .smallestFile(smallestFile)
                .largestFile(largestFile)
                .filesWithUnexpectedErrors(List.of())
                .stopTriggerPaths(List.of())
                .statusCounts(Map.of())
                .build();

        // When
        String report = ProcessingStatisticsPrintService.render(stats);

        // Then
        assertThat(report)
                .contains(Constants.SIZE_BOUNDARY_FILES_HEADER)
                .contains(Constants.MIN_SIZE_FILE_PREFIX)
                .contains("Small.java")
                .contains(Constants.MAX_SIZE_FILE_PREFIX)
                .contains("Large.java");
    }

    @Test
    void render_withSmallestFileOnly_includesMinSizePath() {
        // Given
        FileProcessingStatistic smallestFile = FileProcessingStatistic.convert(
                FileProcessingResultCreator.createResult(FileProcessingStatus.CHECKED, Path.of("Tiny.java"), 1, false));
        AggregatedProcessingStatistic stats = AggregatedProcessingStatistic.builder()
                .fileCount(1)
                .totalSizeInBytes(1)
                .totalProcessingTimeNanos(0)
                .totalParsingTimeNanos(0)
                .totalSortingTimeNanos(0)
                .totalSerializationTimeNanos(0)
                .totalFormattingTimeNanos(0)
                .smallestFile(smallestFile)
                .filesWithUnexpectedErrors(List.of())
                .stopTriggerPaths(List.of())
                .statusCounts(Map.of())
                .build();

        // When
        String report = ProcessingStatisticsPrintService.render(stats);

        // Then
        assertThat(report)
                .contains(Constants.MIN_SIZE_FILE_PREFIX, "Tiny.java")
                .doesNotContain(Constants.MAX_SIZE_FILE_PREFIX);
    }

    @Test
    void render_withUnexpectedErrors_listsMetricsAndErrorPathsInOrder() {
        // Given
        Path brokenPath = Path.of("zeta", "Broken.java");
        Path failurePath = Path.of("alpha", "Failure.java");
        AggregatedProcessingStatistic stats = AggregatedProcessingStatistic.builder()
                .fileCount(2)
                .filesWithUnexpectedErrors(List.of(brokenPath, failurePath))
                .stopTriggerPaths(List.of())
                .statusCounts(Map.of())
                .build();

        // When
        String report = ProcessingStatisticsPrintService.render(stats);

        // Then
        assertThat(report)
                .startsWith(System.lineSeparator())
                .containsPattern(Constants.SUMMARY_HEADER_PATTERN)
                .containsSubsequence(
                        Constants.FILES_PROCESSED,
                        Constants.TOTAL_SIZE,
                        Constants.AVERAGE_SIZE,
                        Constants.MIN_SIZE,
                        Constants.MAX_SIZE,
                        Constants.WALL_CLOCK_TIME,
                        Constants.TOTAL_CPU_TIME,
                        Constants.PREPROCESSING_TIME_SHARE,
                        Constants.PARSING_TIME_SHARE,
                        Constants.SORTING_TIME_SHARE,
                        Constants.SERIALIZATION_TIME_SHARE,
                        Constants.FORMATTING_TIME_SHARE,
                        Constants.AVERAGE_PROCESSING_TIME,
                        Constants.FILES_WITH_UNEXPECTED_ERRORS,
                        Constants.UNEXPECTED_ERROR_FILES_HEADER,
                        "- " + PathDisplayFormatUtil.abbreviatePathForDisplay(failurePath, 120),
                        "- " + PathDisplayFormatUtil.abbreviatePathForDisplay(brokenPath, 120));
    }

    @Test
    void render_withoutUnexpectedErrors_printsNoneBullet() {
        // Given
        AggregatedProcessingStatistic stats = AggregatedProcessingStatistic.builder()
                .fileCount(0)
                .totalSizeInBytes(0)
                .totalProcessingTimeNanos(0)
                .totalParsingTimeNanos(0)
                .totalSortingTimeNanos(0)
                .totalSerializationTimeNanos(0)
                .totalFormattingTimeNanos(0)
                .filesWithUnexpectedErrors(List.of())
                .stopTriggerPaths(List.of())
                .statusCounts(Map.of())
                .build();

        // When
        String report = ProcessingStatisticsPrintService.render(stats);

        // Then
        assertThat(report)
                .contains(Constants.UNEXPECTED_ERROR_FILES_HEADER + " none")
                .doesNotContain(Constants.UNEXPECTED_ERROR_FILES_HEADER + System.lineSeparator());
    }

    @UtilityClass
    private static final class Constants {
        private static final String AVERAGE_PROCESSING_TIME = "| Average processing time";
        private static final String AVERAGE_SIZE = "| Average size";
        private static final String FILES_PROCESSED = "| Files processed";
        private static final String FILES_WITH_UNEXPECTED_ERRORS = "| Files with unexpected errors";
        private static final String FORMATTING_TIME_SHARE = "| Formatting time (share)";
        private static final String MAX_SIZE = "| Max size";
        private static final String MAX_SIZE_FILE_PREFIX = "Max size file:";
        private static final String MIN_SIZE = "| Min size";
        private static final String MIN_SIZE_FILE_PREFIX = "Min size file:";
        private static final String PARSING_TIME_SHARE = "| Parsing time (share)";
        private static final String PREPROCESSING_TIME_SHARE = "| Preprocessing time (share)";
        private static final String SERIALIZATION_TIME_SHARE = "| Serialization time (share)";
        private static final String SIZE_BOUNDARY_FILES_HEADER = "Size boundary files:";
        private static final String SORTING_TIME_SHARE = "| Sorting time (share)";
        private static final String SUMMARY_HEADER_PATTERN = "(?m)^\\| JHarmonization summary\\s*\\|$";
        private static final String TOTAL_CPU_TIME = "| Total CPU time";
        private static final String TOTAL_SIZE = "| Total size";
        private static final String UNEXPECTED_ERROR_FILES_HEADER = "Unexpected internal error files:";
        private static final String WALL_CLOCK_TIME = "| Wall-clock time";
    }
}
