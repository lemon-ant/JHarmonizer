// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.core.processing_stat;

import io.github.lemon_ant.jharmonizer.core.flow.FileProcessingResult;
import io.github.lemon_ant.jharmonizer.core.flow.FileProcessingStatus;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.LongAdder;
import java.util.stream.Collector;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import lombok.experimental.UtilityClass;
import org.jspecify.annotations.Nullable;

/**
 * Collector-based aggregation of per-file processing statistics. File sizes count UTF-8 bytes in the original source.
 * Thread-safe and suitable for use with parallel streams.
 */
@UtilityClass
// TODO Review this
public class FlowProcessingStats {

    // Collector for parallel processing
    /**
     * Creates a stream collector that aggregates per-file results into flow-level statistics.
     *
     * @return a collector producing an {@link AggregatedProcessingStatistic}
     */
    @NonNull
    public Collector<FileProcessingResult, ?, AggregatedProcessingStatistic> statsCollector() {
        return Collector.of(
                StatsContainer::new,
                StatsContainer::accumulate,
                StatsContainer::combine,
                StatsContainer::toAggregatedStats,
                Collector.Characteristics.CONCURRENT,
                Collector.Characteristics.UNORDERED);
    }

    // Aggregated statistics after full parse run
    @Value
    public static class AggregatedProcessingStatistic {
        public static final int MAX_PATH_LENGTH = 100;

        long fileCount;

        @NonNull
        List<@NonNull Path> filesWithUnexpectedErrors;

        @Nullable
        FileProcessingStatistic largestFile;

        @Nullable
        FileProcessingStatistic smallestFile;

        @NonNull
        Map<@NonNull FileProcessingStatus, @NonNull Long> statusCounts;

        @NonNull
        List<@NonNull Path> stopTriggerPaths;

        long totalFormattingTimeNanos;
        long totalParsingTimeNanos;
        long totalPreprocessingTimeNanos;
        long totalProcessingTimeNanos;
        long totalSerializationTimeNanos;
        long totalSizeInBytes;
        long totalSortingTimeNanos;
        long wallClockTimeNanos;

        @Builder(access = AccessLevel.PACKAGE)
        private AggregatedProcessingStatistic(
                long fileCount,
                long totalSizeInBytes,
                long totalProcessingTimeNanos,
                long totalPreprocessingTimeNanos,
                long totalParsingTimeNanos,
                long totalSortingTimeNanos,
                long totalSerializationTimeNanos,
                long totalFormattingTimeNanos,
                long wallClockTimeNanos,
                @Nullable FileProcessingStatistic smallestFile,
                @Nullable FileProcessingStatistic largestFile,
                @NonNull List<@NonNull Path> filesWithUnexpectedErrors,
                @NonNull List<@NonNull Path> stopTriggerPaths,
                @NonNull Map<@NonNull FileProcessingStatus, @NonNull Long> statusCounts) {
            this.fileCount = fileCount;
            this.totalSizeInBytes = totalSizeInBytes;
            this.totalProcessingTimeNanos = totalProcessingTimeNanos;
            this.totalPreprocessingTimeNanos = totalPreprocessingTimeNanos;
            this.totalParsingTimeNanos = totalParsingTimeNanos;
            this.totalSortingTimeNanos = totalSortingTimeNanos;
            this.totalSerializationTimeNanos = totalSerializationTimeNanos;
            this.totalFormattingTimeNanos = totalFormattingTimeNanos;
            this.wallClockTimeNanos = wallClockTimeNanos;
            this.smallestFile = smallestFile;
            this.largestFile = largestFile;
            this.filesWithUnexpectedErrors = Collections.unmodifiableList(filesWithUnexpectedErrors);
            this.stopTriggerPaths = Collections.unmodifiableList(stopTriggerPaths);
            this.statusCounts = Collections.unmodifiableMap(statusCounts);
        }

        /**
         * Computes the number of files that do not conform to the expected order or formatting.
         * Relevant for check flows where {@code REORDERED} and {@code FORMATTED} indicate violations.
         *
         * @return count of non-conforming files
         */
        public long computeNonConformingFileCount() {
            return statusCounts.getOrDefault(FileProcessingStatus.REORDERED, 0L)
                    + statusCounts.getOrDefault(FileProcessingStatus.FORMATTED, 0L);
        }

        // Average time spent on processing a file
        /**
         * Calculates the average processing time per file.
         *
         * @return the average processing time in nanoseconds
         */
        long calculateAverageProcessingTime() {
            return fileCount > 0 ? totalProcessingTimeNanos / fileCount : 0;
        }

        /**
         * Calculates the average original source file size.
         *
         * @return the average size in bytes
         */
        long calculateAverageSize() {
            return fileCount > 0 ? totalSizeInBytes / fileCount : 0;
        }

        /**
         * Calculates the formatting time percentage.
         *
         * @return the formatting time percentage
         */
        double calculateFormattingTimePercent() {
            return calculatePhasePercent(totalFormattingTimeNanos);
        }

        /**
         * Calculates the parsing time percentage.
         *
         * @return the parsing time percentage
         */
        double calculateParsingTimePercent() {
            return calculatePhasePercent(totalParsingTimeNanos);
        }

        /** Calculates the preprocessing share of total processing time. */
        double calculatePreprocessingTimePercent() {
            return calculatePhasePercent(totalPreprocessingTimeNanos);
        }

        /**
         * Calculates the serialization time percentage.
         *
         * @return the serialization time percentage
         */
        double calculateSerializationTimePercent() {
            return calculatePhasePercent(totalSerializationTimeNanos);
        }

        /**
         * Calculates the sorting time percentage.
         *
         * @return the sorting time percentage
         */
        double calculateSortingTimePercent() {
            return calculatePhasePercent(totalSortingTimeNanos);
        }

        private double calculatePhasePercent(long phaseTotalNanos) {
            if (totalProcessingTimeNanos <= 0) {
                return 0D;
            }
            return (phaseTotalNanos * 100D) / totalProcessingTimeNanos;
        }
    }

    // Statistics container for collector
    static class StatsContainer {
        private final LongAdder count = new LongAdder();
        private final Map<FileProcessingStatus, LongAdder> fileStatusCounts = new ConcurrentHashMap<>();
        private final AtomicReference<FileProcessingStatistic> maxSize = new AtomicReference<>();
        private final AtomicReference<FileProcessingStatistic> minSize = new AtomicReference<>();
        private final List<Path> stopTriggerFilePaths = Collections.synchronizedList(new ArrayList<>());
        private final LongAdder totalFormattingTime = new LongAdder();
        private final LongAdder totalParsingTime = new LongAdder();
        private final LongAdder totalPreprocessingTime = new LongAdder();
        private final LongAdder totalSerializationTime = new LongAdder();
        private final LongAdder totalSize = new LongAdder();
        private final LongAdder totalSortingTime = new LongAdder();
        private final LongAdder totalTime = new LongAdder();
        private final List<Path> unexpectedErrorPaths = Collections.synchronizedList(new ArrayList<>());
        private final AtomicLong wallClockStartNanos = new AtomicLong(System.nanoTime());

        /**
         * Accumulates a single per-file processing result into this container.
         *
         * @param fileProcessingResult the per-file result to accumulate
         */
        void accumulate(@NonNull FileProcessingResult fileProcessingResult) {
            FileProcessingStatistic fileStatistic = FileProcessingStatistic.convert(fileProcessingResult);
            count.increment();
            totalSize.add(fileStatistic.getSizeInBytes());
            totalTime.add(fileStatistic.getProcessingTimeNanos());
            totalPreprocessingTime.add(fileProcessingResult.getPreprocessingTimeInNanos());
            totalParsingTime.add(fileProcessingResult.getParsingStatistic().getParsingTimeInNanos());
            totalSortingTime.add(fileProcessingResult.getSortingStatistic().getSortingTimeInNanos());
            totalSerializationTime.add(fileStatistic.getSerializationTimeNanos());
            totalFormattingTime.add(
                    fileProcessingResult.getFormattingStatistic().getFormattingTimeInNanos());
            FileProcessingStatus fileProcessingStatus = fileProcessingResult.getFileProcessingStatus();
            if (fileProcessingStatus == FileProcessingStatus.ERROR) {
                unexpectedErrorPaths.add(fileProcessingResult.getPath());
            }
            if (fileProcessingResult.isStopRequested()) {
                stopTriggerFilePaths.add(fileProcessingResult.getPath());
            }
            fileStatusCounts
                    .computeIfAbsent(fileProcessingStatus, key -> new LongAdder())
                    .increment();

            minSize.accumulateAndGet(
                    fileStatistic,
                    (current, next) ->
                            current == null || next.getSizeInBytes() < current.getSizeInBytes() ? next : current);

            maxSize.accumulateAndGet(
                    fileStatistic,
                    (current, next) ->
                            current == null || next.getSizeInBytes() > current.getSizeInBytes() ? next : current);
        }

        /**
         * Merges another container into this one.
         *
         * @param other the container to merge
         * @return this container
         */
        @NonNull
        StatsContainer combine(@NonNull StatsContainer other) {
            wallClockStartNanos.accumulateAndGet(other.wallClockStartNanos.get(), Math::min);
            count.add(other.count.sum());
            totalSize.add(other.totalSize.sum());
            totalTime.add(other.totalTime.sum());
            totalPreprocessingTime.add(other.totalPreprocessingTime.sum());
            totalParsingTime.add(other.totalParsingTime.sum());
            totalSortingTime.add(other.totalSortingTime.sum());
            totalSerializationTime.add(other.totalSerializationTime.sum());
            totalFormattingTime.add(other.totalFormattingTime.sum());
            unexpectedErrorPaths.addAll(other.unexpectedErrorPaths);
            stopTriggerFilePaths.addAll(other.stopTriggerFilePaths);
            other.fileStatusCounts.forEach((fileProcessingStatus, adder) -> fileStatusCounts
                    .computeIfAbsent(fileProcessingStatus, key -> new LongAdder())
                    .add(adder.sum()));

            minSize.accumulateAndGet(
                    other.minSize.get(),
                    (current, next) ->
                            current == null || (next != null && next.getSizeInBytes() < current.getSizeInBytes())
                                    ? next
                                    : current);

            maxSize.accumulateAndGet(
                    other.maxSize.get(),
                    (current, next) ->
                            current == null || (next != null && next.getSizeInBytes() > current.getSizeInBytes())
                                    ? next
                                    : current);

            return this;
        }

        /**
         * Finalizes the accumulated statistics into an immutable result.
         *
         * @return the aggregated processing statistics
         */
        @NonNull
        @SuppressWarnings("PMD.UseConcurrentHashMap")
        AggregatedProcessingStatistic toAggregatedStats() {
            long wallClockElapsedNanos = System.nanoTime() - wallClockStartNanos.get();
            Map<FileProcessingStatus, Long> resolvedStatusCounts = new EnumMap<>(FileProcessingStatus.class);
            fileStatusCounts.forEach(
                    (fileProcessingStatus, adder) -> resolvedStatusCounts.put(fileProcessingStatus, adder.sum()));
            return AggregatedProcessingStatistic.builder()
                    .fileCount(count.sum())
                    .totalSizeInBytes(totalSize.sum())
                    .totalProcessingTimeNanos(totalTime.sum())
                    .totalPreprocessingTimeNanos(totalPreprocessingTime.sum())
                    .totalParsingTimeNanos(totalParsingTime.sum())
                    .totalSortingTimeNanos(totalSortingTime.sum())
                    .totalSerializationTimeNanos(totalSerializationTime.sum())
                    .totalFormattingTimeNanos(totalFormattingTime.sum())
                    .wallClockTimeNanos(wallClockElapsedNanos)
                    .smallestFile(minSize.get())
                    .largestFile(maxSize.get())
                    .filesWithUnexpectedErrors(new ArrayList<>(unexpectedErrorPaths))
                    .stopTriggerPaths(new ArrayList<>(stopTriggerFilePaths))
                    .statusCounts(resolvedStatusCounts)
                    .build();
        }
    }
}
