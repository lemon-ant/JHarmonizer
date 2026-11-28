// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.core.flow;

import static io.github.lemon_ant.jharmonizer.core.flow.FileProcessingStatus.defineFileProcessingStatus;
import static io.github.lemon_ant.jharmonizer.core.flow.FlowResultUtils.buildFullyOffFileSkippedResult;
import static io.github.lemon_ant.jharmonizer.core.flow.FlowResultUtils.buildSyntheticParsingStatistic;

import io.github.lemon_ant.jharmonizer.core.files_handler.SrcFilesHandler;
import io.github.lemon_ant.jharmonizer.core.formatter.Formatter;
import io.github.lemon_ant.jharmonizer.core.formatter.FormattingResult;
import io.github.lemon_ant.jharmonizer.core.optout.JHarmonizerOptOutMode;
import io.github.lemon_ant.jharmonizer.core.preprocessor.UnicodeTranslatedSrcFile;
import io.github.lemon_ant.jharmonizer.core.sorter.Sorter;
import io.github.lemon_ant.jharmonizer.core.sorter.SortingStatistic;
import io.github.lemon_ant.jharmonizer.core.translator.ParsingResult;
import io.github.lemon_ant.jharmonizer.core.translator.SerializationStatistic;
import io.github.lemon_ant.jharmonizer.core.translator.SpoonModelBuildException;
import io.github.lemon_ant.jharmonizer.core.translator.SrcAstTranslator;
import io.github.lemon_ant.jharmonizer.core.translator.spoon.PrinterConfig;
import io.github.lemon_ant.jharmonizer.core.translator.spoon.SpoonAstModel;
import lombok.NonNull;

/**
 * Flow that rewrites source files in-place according to the configured ordering and formatting rules.
 * Optionally renames the original file to a backup before overwriting it.
 */
public class ReorderFlow extends AbstractSrcProcessingFlow {
    private final boolean backupsEnabled;

    /**
     * Creates a flow that rewrites sources in place and optionally saves backups before overwriting files.
     *
     * @param formatter the formatter used after sorting
     * @param backupsEnabled whether rewritten files should keep a backup copy
     * @param sorter the sorter used to reorder members
     * @param printerConfig the printer configuration
     */
    public ReorderFlow(
            @NonNull Formatter formatter,
            boolean backupsEnabled,
            @NonNull Sorter sorter,
            @NonNull PrinterConfig printerConfig) {
        super(formatter, sorter, printerConfig);
        this.backupsEnabled = backupsEnabled;
    }

    @Override
    public boolean isModifyingFlow() {
        return true;
    }

    @Override
    public boolean isSuccessful(boolean hasModifications) {
        return true;
    }

    /**
     * Processes the source.
     *
     * @param unicodeTranslatedSrcFile the source file
     * @return the result
     */
    @NonNull
    @Override
    FileProcessingResult processSrc(@NonNull UnicodeTranslatedSrcFile unicodeTranslatedSrcFile) {
        ParsingResult parsingResult;
        try {
            parsingResult = SrcAstTranslator.parse(unicodeTranslatedSrcFile);
        } catch (SpoonModelBuildException exception) {
            return processSrcWithFormattingOnlyFallback(unicodeTranslatedSrcFile, exception);
        }
        SpoonAstModel parsedSpoonAstModel = parsingResult.getSpoonAstModel();
        if (parsedSpoonAstModel.getOptOuts().hasFileOptOutMode(JHarmonizerOptOutMode.FULLY_OFF)) {
            return buildFullyOffFileSkippedResult(unicodeTranslatedSrcFile, parsingResult, "all harmonization");
        }

        SortingSerializationAndFormattingResult sortingSerializationAndFormattingResult =
                sortSerializeAndFormatSrc(unicodeTranslatedSrcFile, parsedSpoonAstModel, "sorting");
        SortingAndSerializationResult sortingAndSerializationResult =
                sortingSerializationAndFormattingResult.getSortingAndSerializationResult();

        boolean hasChanges = !unicodeTranslatedSrcFile
                .getOriginalSrcCode()
                .equals(sortingSerializationAndFormattingResult.getFormattedSrcCode());
        if (hasChanges) {
            if (backupsEnabled) {
                SrcFilesHandler.renameToBackup(unicodeTranslatedSrcFile.getPath());
            }
            SrcFilesHandler.overwrite(
                    unicodeTranslatedSrcFile.getPath(), sortingSerializationAndFormattingResult.getFormattedSrcCode());
        }

        return FileProcessingResult.builder()
                .path(unicodeTranslatedSrcFile.getPath())
                .memberRelocations(null)
                .diff(null)
                .parsingStatistic(parsingResult.getParsingStatistic())
                .sortingStatistic(
                        sortingAndSerializationResult.getSortingResult().getSortingStatistic())
                .serializationStatistic(sortingAndSerializationResult.getSerializationStatistic())
                .formattingStatistic(sortingSerializationAndFormattingResult.getFormattingStatistic())
                .fileProcessingStatus(defineFileProcessingStatus(
                        sortingAndSerializationResult.getSortingResult().isReordered(), hasChanges, false))
                .build();
    }

    @NonNull
    private FileProcessingResult processSrcWithFormattingOnlyFallback(
            UnicodeTranslatedSrcFile unicodeTranslatedSrcFile, SpoonModelBuildException exception) {
        FormattingResult formattingResult =
                formatSrcAfterModelBuildFailure(unicodeTranslatedSrcFile, exception.getMessage());
        boolean hasChanges =
                !unicodeTranslatedSrcFile.getOriginalSrcCode().equals(formattingResult.getFormattedSrcCode());
        if (hasChanges) {
            if (backupsEnabled) {
                SrcFilesHandler.renameToBackup(unicodeTranslatedSrcFile.getPath());
            }
            SrcFilesHandler.overwrite(unicodeTranslatedSrcFile.getPath(), formattingResult.getFormattedSrcCode());
        }
        return FileProcessingResult.builder()
                .path(unicodeTranslatedSrcFile.getPath())
                .memberRelocations(null)
                .diff(null)
                .parsingStatistic(buildSyntheticParsingStatistic(unicodeTranslatedSrcFile.getOriginalSrcCode()))
                .sortingStatistic(new SortingStatistic(0))
                .serializationStatistic(new SerializationStatistic(
                        unicodeTranslatedSrcFile.getOriginalSrcCode().length(), 0))
                .formattingStatistic(formattingResult.getFormattingStatistic())
                .fileProcessingStatus(defineFileProcessingStatus(false, hasChanges, false))
                .build();
    }
}
