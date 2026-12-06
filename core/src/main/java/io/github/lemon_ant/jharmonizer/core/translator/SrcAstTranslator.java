// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.core.translator;

import static io.github.lemon_ant.jharmonizer.core.translator.spoon.SpoonTypeTreeUtils.streamTopLevelAndMemberTypes;

import io.github.lemon_ant.jharmonizer.core.preprocessor.UnicodeTranslatedSrcFile;
import io.github.lemon_ant.jharmonizer.core.translator.spoon.PrinterConfig;
import io.github.lemon_ant.jharmonizer.core.translator.spoon.SpoonAstModel;
import io.github.lemon_ant.jharmonizer.core.translator.spoon.SpoonParser;
import io.github.lemon_ant.jharmonizer.core.translator.spoon.SpoonPrintingInput;
import io.github.lemon_ant.jharmonizer.core.translator.spoon.SpoonSrcPrinter;
import io.github.lemon_ant.jharmonizer.core.utilities.StopWatch;
import io.github.lemon_ant.jharmonizer.core.utilities.StopWatch.TimedResult;
import java.nio.charset.StandardCharsets;
import java.util.IntSummaryStatistics;
import lombok.NonNull;
import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;
import spoon.reflect.declaration.CtCompilationUnit;
import spoon.reflect.declaration.CtTypeMember;
import spoon.reflect.visitor.filter.TypeFilter;

/**
 * Facade for parsing Java source files into Spoon AST models and serializing them back to source code.
 * Wraps {@link SpoonParser} and the Spoon source-printer, adding per-phase timing statistics.
 */
@Slf4j
@UtilityClass
public final class SrcAstTranslator {

    @NonNull
    private static final TypeFilter<CtTypeMember> TYPE_MEMBER_FILTER = new TypeFilter<>(CtTypeMember.class);

    /**
     * Parses the original text of a preprocessed source file.
     *
     * @param unicodeTranslatedSrcFile the source file prepared by the flow
     * @return the parsing result containing the Spoon model and parsing statistics
     */
    @SuppressWarnings("PMD.GuardLogStatement")
    @NonNull
    public static ParsingResult parse(@NonNull UnicodeTranslatedSrcFile unicodeTranslatedSrcFile) {
        log.trace("Parsing {}", unicodeTranslatedSrcFile.getPath());

        TimedResult<SpoonAstModel> parsingTimedResult =
                StopWatch.measure(() -> SpoonParser.parseJavaSrcFile(unicodeTranslatedSrcFile));

        SpoonAstModel spoonASTModel = parsingTimedResult.getResult();
        ParsingStatistic statistic =
                createParsingStatistic(unicodeTranslatedSrcFile.getOriginalSrcCode(), parsingTimedResult);
        return new ParsingResult(statistic, spoonASTModel);
    }

    /**
     * Serializes declarations in AST order and applies selected annotation orders.
     *
     * @param printingInput shared AST and source context with the annotation orders to print
     * @param printerConfig the source printer settings for this invocation
     * @return the serialization result containing the source code and statistics
     */
    @SuppressWarnings("PMD.GuardLogStatement")
    @NonNull
    public static SerializationResult serialize(
            @NonNull SpoonPrintingInput printingInput, @NonNull PrinterConfig printerConfig) {
        log.trace("Serializing {}", printingInput.getUnicodeTranslatedSrcFile().getPath());

        TimedResult<SerializedSrcWithSkippedTypeRanges> serializationTimedResult =
                StopWatch.measure(() -> SpoonSrcPrinter.serializeCompilationUnit(printingInput, printerConfig));
        SerializedSrcWithSkippedTypeRanges serializedSrcWithSkippedTypeRanges = serializationTimedResult.getResult();

        return new SerializationResult(
                new SerializationStatistic(
                        serializedSrcWithSkippedTypeRanges
                                .getSerializedSrcCode()
                                .length(),
                        serializationTimedResult.getNanos()),
                serializedSrcWithSkippedTypeRanges);
    }

    @NonNull
    private static ParsingStatistic createParsingStatistic(
            String originalSrcCode, TimedResult<SpoonAstModel> parsingTimedResult) {
        SpoonAstModel spoonASTModel = parsingTimedResult.getResult();
        CtCompilationUnit compilationUnit = spoonASTModel.getCompilationUnit();

        IntSummaryStatistics memberCountsByType = streamTopLevelAndMemberTypes(compilationUnit)
                .mapToInt(type -> type.getElements(TYPE_MEMBER_FILTER).size())
                .summaryStatistics();

        return new ParsingStatistic(
                originalSrcCode.length(),
                originalSrcCode.getBytes(StandardCharsets.UTF_8).length,
                // Sum the CtTypeMember counts for each type's subtree, including the type itself and implicit members.
                // For interface Outer { interface Inner {} }, Outer contributes 2 (Outer and Inner) and Inner adds 1.
                Math.toIntExact(memberCountsByType.getSum()),
                // getDeclaredTypes() lists only top-level declarations, so this counts Outer once.
                compilationUnit.getDeclaredTypes().size(),
                // mapToInt emits one size per top-level or nested member type, so Outer and Inner give a count of 2.
                Math.toIntExact(memberCountsByType.getCount()),
                parsingTimedResult.getNanos());
    }
}
