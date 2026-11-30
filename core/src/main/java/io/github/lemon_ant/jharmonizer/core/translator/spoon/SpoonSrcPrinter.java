// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.core.translator.spoon;

import static io.github.lemon_ant.jharmonizer.core.config.unified.UnifiedSeparator.HEADER;
import static io.github.lemon_ant.jharmonizer.core.config.unified.UnifiedSeparator.NEW_LINE;
import static io.github.lemon_ant.jharmonizer.core.spoon.SpoonGroupSeparatorUtils.resolveSeparator;
import static io.github.lemon_ant.jharmonizer.core.spoon.SpoonTypeUtils.findEffectiveMemberStart;
import static io.github.lemon_ant.jharmonizer.core.spoon.SpoonTypeUtils.streamExplicitSrcTypeMembers;
import static io.github.lemon_ant.jharmonizer.core.translator.spoon.SpoonTypeMemberUtils.findEffectiveMemberEnd;
import static io.github.lemon_ant.jharmonizer.core.translator.spoon.SpoonTypeMemberUtils.findLeadingTypeCommentStart;
import static io.github.lemon_ant.jharmonizer.core.translator.spoon.SpoonTypeMemberUtils.hasLeadingCommentOnSeparateLine;
import static io.github.lemon_ant.jharmonizer.core.translator.spoon.SpoonTypeMemberUtils.hasMatchingLeadingComment;

import io.github.lemon_ant.jharmonizer.core.preprocessor.UnicodeTranslatedSrcFile;
import io.github.lemon_ant.jharmonizer.core.spoon.SpoonGroupSeparatorUtils.GroupSeparator;
import io.github.lemon_ant.jharmonizer.core.spoon.SpoonTypeUtils;
import io.github.lemon_ant.jharmonizer.core.translator.SerializedSrcWithSkippedTypeRanges;
import io.github.lemon_ant.jharmonizer.core.translator.SrcCharacterRange;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.NonNull;
import lombok.experimental.UtilityClass;
import spoon.reflect.cu.SourcePosition;
import spoon.reflect.declaration.CtCompilationUnit;
import spoon.reflect.declaration.CtEnum;
import spoon.reflect.declaration.CtField;
import spoon.reflect.declaration.CtType;
import spoon.reflect.declaration.CtTypeMember;

/** Renders declarations and annotation groups from the original source using per-call settings. */
@UtilityClass
public final class SpoonSrcPrinter {

    /**
     * Prints declarations in AST order and annotations in the selected source-fragment order.
     * @param printingInput working AST, selected annotation orders, original source, and excluded types
     * @param printerConfig the spacing configuration for this invocation
     * @return printed source and immutable skipped-type ranges
     */
    @NonNull
    public static SerializedSrcWithSkippedTypeRanges serializeCompilationUnit(
            @NonNull SpoonPrintingInput printingInput, @NonNull PrinterConfig printerConfig) {
        CtCompilationUnit compilationUnit = printingInput.getCompilationUnit();
        if (SpoonTypeTreeUtils.hasNoDeclaredTypes(compilationUnit)) {
            SrcPrinterOutput srcPrinterOutput = new SrcPrinterOutput(printingInput);
            srcPrinterOutput.printSrcRange(
                    0,
                    printingInput
                            .getUnicodeTranslatedSrcFile()
                            .getOriginalSrcCode()
                            .length());
            return new SerializedSrcWithSkippedTypeRanges(srcPrinterOutput.toString(), Map.of());
        }
        return new Serialization(printingInput, printerConfig).serializeCompilationUnit(compilationUnit);
    }

    /** Confines mutable printing state to one invocation. */
    private static final class Serialization {

        @NonNull
        private final PrinterConfig printerConfig;

        @NonNull
        @SuppressWarnings("PMD.UseConcurrentHashMap")
        private final Map<CtType<?>, SrcCharacterRange> sortingSkippedTypeRanges = new HashMap<>();

        @NonNull
        private final Set<CtType<?>> sortingSkippedTypes;

        @NonNull
        private final SrcPrinterOutput srcPrinterOutput;

        @NonNull
        private final UnicodeTranslatedSrcFile unicodeTranslatedSrcFile;

        private static boolean needsSeparatorBefore(CtTypeMember member, boolean first) {
            return member instanceof CtType<?>
                    || (!first && !(member instanceof CtField<?>))
                    || !member.getAnnotations().isEmpty();
        }

        private Serialization(SpoonPrintingInput printingInput, PrinterConfig printerConfig) {
            this.srcPrinterOutput = new SrcPrinterOutput(printingInput);
            this.unicodeTranslatedSrcFile = printingInput.getUnicodeTranslatedSrcFile();
            this.sortingSkippedTypes = printingInput.getSortingSkippedTypes();
            this.printerConfig = printerConfig;
        }

        private int findRootTypeEnd(CtType<?> rootType) {
            int reportedOriginalEnd = rootType.getPosition().getSourceEnd();
            String translatedSrcCode = unicodeTranslatedSrcFile.getTranslatedSrcCode();
            // In compilable Java, a final translated backslash can only occur in a line comment.
            // TODO(Spoon 11.5.0): In EscapedBackslashFooter (printer scenario 16), the reported type range stops
            // before the six-character escape ending its attached line comment. printTail would move it to a new line.
            // Drop this extension once the type range includes the final backslash's full spelling, escaped or literal.
            if (translatedSrcCode.endsWith("\\")
                    && reportedOriginalEnd + 1
                            >= unicodeTranslatedSrcFile.findOriginalOffset(translatedSrcCode.length() - 1)) {
                return unicodeTranslatedSrcFile.getOriginalSrcCode().length() - 1;
            }
            return reportedOriginalEnd;
        }

        private boolean needsSeparatorAfter(CtTypeMember member) {
            return printerConfig.isBlankLineBetweenFields()
                    || !(member instanceof CtField<?>)
                    || !member.getAnnotations().isEmpty();
        }

        private void printMemberSeparator(
                CtTypeMember member,
                boolean first,
                boolean separatorAfterPrevious,
                Set<Integer> memberEndLines,
                int typeStartLine) {
            GroupSeparator groupSeparator = resolveSeparator(member);
            boolean leadingComment = printerConfig.isBlankLineBeforeComment()
                    && hasLeadingCommentOnSeparateLine(member, memberEndLines, typeStartLine);
            if (separatorAfterPrevious
                    || needsSeparatorBefore(member, first)
                    || leadingComment
                    || groupSeparator.getType() == HEADER
                    || (groupSeparator.getType() == NEW_LINE && !first)) {
                srcPrinterOutput.writeln();
            }
            String headerText = groupSeparator.getHeaderText();
            if (headerText != null && !hasMatchingLeadingComment(member, headerText)) {
                srcPrinterOutput.printGroupHeader(findEffectiveMemberStart(member), headerText);
            }
        }

        private void printType(CtType<?> type, int typeStart, int typeEnd) {
            SourcePosition position = type.getPosition();
            if (sortingSkippedTypes.contains(type)) {
                int start = srcPrinterOutput.getPrintedLength();
                srcPrinterOutput.printFragment(typeStart, typeEnd);
                sortingSkippedTypeRanges.put(type, new SrcCharacterRange(start, srcPrinterOutput.getPrintedLength()));
                return;
            }
            List<CtTypeMember> members = streamExplicitSrcTypeMembers(type).toList();
            if (members.isEmpty()) {
                srcPrinterOutput.printFragment(typeStart, typeEnd);
                return;
            }
            int[] memberStarts = members.stream()
                    .mapToInt(SpoonTypeUtils::findEffectiveMemberStart)
                    .sorted()
                    .toArray();
            srcPrinterOutput.printFragment(typeStart, memberStarts[0] - 1);
            printTypeMembers(
                    members,
                    memberStarts,
                    position.getLine(),
                    printerConfig.isBlankLineAfterTypeHeader() || type instanceof CtEnum<?>);
            int lastMemberEnd = members.stream()
                    .mapToInt(SpoonTypeMemberUtils::findEffectiveMemberEnd)
                    .max()
                    .orElseThrow(IllegalStateException::new);
            srcPrinterOutput.printFragment(lastMemberEnd + 1, typeEnd);
        }

        private void printTypeMember(CtTypeMember member, int... memberStarts) {
            if (member instanceof CtType<?> nestedType) {
                printType(
                        nestedType,
                        findEffectiveMemberStart(nestedType),
                        nestedType.getPosition().getSourceEnd());
                return;
            }
            // Locate the next original declaration even after sorting; equal starts can occur in multi-field
            // declarations.
            int boundary =
                    Arrays.binarySearch(memberStarts, member.getPosition().getSourceEnd() + 1);
            int nextIndex = boundary < 0 ? -boundary - 1 : boundary;
            int end = nextIndex < memberStarts.length ? memberStarts[nextIndex] - 1 : findEffectiveMemberEnd(member);
            srcPrinterOutput.printFragment(findEffectiveMemberStart(member), end);
        }

        private void printTypeMembers(
                List<CtTypeMember> members, int[] memberStarts, int typeStartLine, boolean headerSeparator) {
            Set<Integer> memberEndLines = printerConfig.isBlankLineBeforeComment()
                    ? members.stream()
                            .map(member -> member.getPosition().getEndLine())
                            .collect(Collectors.toUnmodifiableSet())
                    : Set.of();
            boolean first = true;
            boolean separatorAfterPrevious = headerSeparator;
            for (CtTypeMember member : members) {
                printMemberSeparator(member, first, separatorAfterPrevious, memberEndLines, typeStartLine);
                printTypeMember(member, memberStarts);
                separatorAfterPrevious = needsSeparatorAfter(member);
                first = false;
            }
        }

        @NonNull
        private SerializedSrcWithSkippedTypeRanges serializeCompilationUnit(CtCompilationUnit compilationUnit) {
            List<CtType<?>> rootTypes = compilationUnit.getDeclaredTypes();
            int firstTypeStart = rootTypes.stream()
                    .mapToInt(SpoonTypeUtils::findEffectiveMemberStart)
                    .min()
                    .orElseThrow(IllegalStateException::new);
            int firstTypeCommentStart =
                    findLeadingTypeCommentStart(unicodeTranslatedSrcFile, compilationUnit, firstTypeStart);
            if (srcPrinterOutput.printFragment(0, firstTypeCommentStart - 1)) {
                srcPrinterOutput.writeln();
            }
            int lastTypeEnd = -1;
            boolean first = true;
            for (CtType<?> rootType : rootTypes) {
                if (!first) {
                    srcPrinterOutput.writeln();
                }
                int typeStart = findEffectiveMemberStart(rootType);
                int typeEnd = findRootTypeEnd(rootType);
                printType(rootType, typeStart == firstTypeStart ? firstTypeCommentStart : typeStart, typeEnd);
                lastTypeEnd = Math.max(lastTypeEnd, typeEnd);
                first = false;
            }
            // Spoon's type range can include trailing comments; copying after its end prevents duplicates.
            srcPrinterOutput.printTail(lastTypeEnd + 1);
            // This invocation owns the map exclusively; the result wraps it once.
            return new SerializedSrcWithSkippedTypeRanges(srcPrinterOutput.toString(), sortingSkippedTypeRanges);
        }
    }
}
