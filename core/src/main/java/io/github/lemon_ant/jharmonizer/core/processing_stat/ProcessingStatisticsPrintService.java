// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.core.processing_stat;

import static io.github.lemon_ant.jharmonizer.core.processing_stat.HumanReadableFormatsUtils.formatBytes;
import static io.github.lemon_ant.jharmonizer.core.processing_stat.HumanReadableFormatsUtils.formatHmsMillisFromNanos;
import static io.github.lemon_ant.jharmonizer.core.processing_stat.HumanReadableFormatsUtils.formatSecondsMicrosecondsFromNanos;
import static io.github.lemon_ant.jharmonizer.core.processing_stat.PathDisplayFormatUtil.abbreviatePathForDisplay;

import io.github.lemon_ant.jharmonizer.core.processing_stat.FlowProcessingStats.AggregatedProcessingStatistic;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import lombok.NonNull;
import lombok.experimental.UtilityClass;
import org.jspecify.annotations.Nullable;

/**
 * Renders processing statistics into a structured log-friendly report.
 */
@UtilityClass
public class ProcessingStatisticsPrintService {
    private static final int DETAIL_PATH_MAX_LENGTH = 120;
    private static final String ELLIPSIS = "...";
    private static final int ELLIPSIS_LENGTH = ELLIPSIS.length();
    private static final String HEADER = "JHarmonization summary";
    private static final int METRIC_WIDTH = "Files with unexpected errors".length() + 1;
    private static final int VALUE_WIDTH = 24;

    /**
     * Builds a pseudo-table report with a dedicated section for unexpected internal errors.
     *
     * @param stats aggregated statistics to print
     * @return formatted multiline report suitable for logs
     */
    @NonNull
    public static String render(@NonNull AggregatedProcessingStatistic stats) {
        List<Path> sortedUnexpectedErrors = stats.getFilesWithUnexpectedErrors().stream()
                .sorted(Comparator.comparing(Path::toString))
                .toList();
        List<String> reportLines = new ArrayList<>();

        reportLines.add("");
        reportLines.add(renderSeparator('='));
        reportLines.add(renderHeaderRow());
        reportLines.add(renderSeparator('='));
        reportLines.add(renderRow("Files processed", String.format(Locale.ROOT, "%,d", stats.getFileCount())));
        reportLines.add(renderRow("Total size", formatBytes(stats.getTotalSizeInBytes())));
        reportLines.add(renderRow("Average size", formatBytes(stats.calculateAverageSize())));
        reportLines.add(renderRow("Min size", formatSize(stats.getSmallestFile())));
        reportLines.add(renderRow("Max size", formatSize(stats.getLargestFile())));
        reportLines.add(renderRow("Wall-clock time", formatHmsMillisFromNanos(stats.getWallClockTimeNanos())));
        reportLines.add(renderRow("Total CPU time", formatHmsMillisFromNanos(stats.getTotalProcessingTimeNanos())));
        reportLines.add(renderRow(
                "Preprocessing time (share)",
                formatPhaseTimeAndPercent(
                        stats.getTotalPreprocessingTimeNanos(), stats.calculatePreprocessingTimePercent())));
        reportLines.add(renderRow(
                "Parsing time (share)",
                formatPhaseTimeAndPercent(stats.getTotalParsingTimeNanos(), stats.calculateParsingTimePercent())));
        reportLines.add(renderRow(
                "Sorting time (share)",
                formatPhaseTimeAndPercent(stats.getTotalSortingTimeNanos(), stats.calculateSortingTimePercent())));
        reportLines.add(renderRow(
                "Serialization time (share)",
                formatPhaseTimeAndPercent(
                        stats.getTotalSerializationTimeNanos(), stats.calculateSerializationTimePercent())));
        reportLines.add(renderRow(
                "Formatting time (share)",
                formatPhaseTimeAndPercent(
                        stats.getTotalFormattingTimeNanos(), stats.calculateFormattingTimePercent())));
        reportLines.add(renderRow(
                "Average processing time",
                formatSecondsMicrosecondsFromNanos(stats.calculateAverageProcessingTime()) + " s/file"));
        reportLines.add(renderRow("Files with unexpected errors", String.valueOf(sortedUnexpectedErrors.size())));
        reportLines.add(renderSeparator('-'));
        addSizeBoundaryPaths(reportLines, stats);

        if (sortedUnexpectedErrors.isEmpty()) {
            reportLines.add("Unexpected internal error files: none");
        } else {
            reportLines.add("Unexpected internal error files:");
            for (Path path : sortedUnexpectedErrors) {
                reportLines.add("- " + abbreviatePathForDisplay(path, DETAIL_PATH_MAX_LENGTH));
            }
        }
        return String.join(System.lineSeparator(), reportLines) + System.lineSeparator();
    }

    /**
     * Builds a brief single-line summary: file count, wall-clock time, total size and error count.
     *
     * @param stats aggregated statistics to summarize
     * @return a compact one-line summary suitable for logs
     */
    @NonNull
    public static String renderMinimal(@NonNull AggregatedProcessingStatistic stats) {
        int unexpectedErrorCount = stats.getFilesWithUnexpectedErrors().size();
        return String.format(
                Locale.ROOT,
                "JHarmonization: %,d file(s), wall-clock %s, %s total%s",
                stats.getFileCount(),
                formatHmsMillisFromNanos(stats.getWallClockTimeNanos()),
                formatBytes(stats.getTotalSizeInBytes()),
                unexpectedErrorCount > 0 ? ", " + unexpectedErrorCount + " unexpected error(s)" : "");
    }

    private static void addSizeBoundaryPaths(List<String> reportLines, AggregatedProcessingStatistic stats) {
        FileProcessingStatistic smallestFile = stats.getSmallestFile();
        FileProcessingStatistic largestFile = stats.getLargestFile();
        if (smallestFile == null && largestFile == null) {
            return;
        }
        reportLines.add("Size boundary files:");
        if (smallestFile != null) {
            reportLines.add(
                    "- Min size file: " + abbreviatePathForDisplay(smallestFile.getPath(), DETAIL_PATH_MAX_LENGTH));
        }
        if (largestFile != null) {
            reportLines.add(
                    "- Max size file: " + abbreviatePathForDisplay(largestFile.getPath(), DETAIL_PATH_MAX_LENGTH));
        }
    }

    @NonNull
    private static String fitCell(@NonNull String value, int maxWidth) {
        if (value.length() <= maxWidth) {
            return value;
        }
        if (maxWidth <= ELLIPSIS_LENGTH) {
            return value.substring(0, maxWidth);
        }
        return value.substring(0, maxWidth - ELLIPSIS_LENGTH) + ELLIPSIS;
    }

    @NonNull
    private static String formatPhaseTimeAndPercent(long phaseTimeNanos, double phasePercent) {
        return formatSecondsMicrosecondsFromNanos(phaseTimeNanos) + " s ("
                + String.format(Locale.ROOT, "%.2f%%", phasePercent) + ")";
    }

    @NonNull
    private static String formatSize(@Nullable FileProcessingStatistic fileProcessingStatistic) {
        if (fileProcessingStatistic == null) {
            return formatBytes(0L);
        }
        return formatBytes(fileProcessingStatistic.getSizeInBytes());
    }

    @NonNull
    private static String renderHeaderRow() {
        return String.format("| %-" + (METRIC_WIDTH + VALUE_WIDTH + 3) + "s |", HEADER);
    }

    @NonNull
    private static String renderRow(@NonNull String metric, @NonNull String value) {
        String metricCell = fitCell(metric, METRIC_WIDTH);
        String valueCell = fitCell(value, VALUE_WIDTH);
        return String.format("| %-" + METRIC_WIDTH + "s | %-" + VALUE_WIDTH + "s |", metricCell, valueCell);
    }

    @NonNull
    private static String renderSeparator(char separatorChar) {
        return String.valueOf(separatorChar).repeat(METRIC_WIDTH + VALUE_WIDTH + 7);
    }
}
