// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.core.translator.spoon;

import static io.github.lemon_ant.jharmonizer.core.utilities.SrcCodeUtils.findContentEndExclusive;
import static io.github.lemon_ant.jharmonizer.core.utilities.SrcCodeUtils.findContentStartWithIndentation;
import static io.github.lemon_ant.jharmonizer.core.utilities.SrcCodeUtils.findIndentationStart;

import io.github.lemon_ant.jharmonizer.core.translator.spoon.annotation.AnnotationSrcGroup;
import io.github.lemon_ant.jharmonizer.core.translator.spoon.annotation.AnnotationSrcGroup.AnnotationSrcFragment;
import io.github.lemon_ant.jharmonizer.core.translator.spoon.annotation.AnnotationSrcGroupRenderer;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import lombok.NonNull;

/** Copies original source ranges into the output buffer and renders selected annotation orders. */
final class SrcPrinterOutput {

    @NonNull
    // Each invocation owns a fresh buffer; capacity cannot accumulate across files.
    @SuppressWarnings("PMD.AvoidStringBufferField")
    private final StringBuilder buffer;

    @NonNull
    private final String lineSeparator;

    @NonNull
    private final NavigableMap<Integer, AnnotationSrcGroup> originalAnnotationSrcGroupsBySrcStart = new TreeMap<>();

    @NonNull
    private final String originalSrcCode;

    @NonNull
    private final Map<Integer, List<AnnotationSrcFragment>> sortedAnnotationSrcFragmentsByGroupSrcStart;

    @Override
    public String toString() {
        return buffer.toString();
    }

    /**
     * Indexes annotation groups by source start and prepares the output buffer.
     * @param printingInput original source, parsed groups, and selected orders
     */
    SrcPrinterOutput(@NonNull SpoonPrintingInput printingInput) {
        this.originalSrcCode = printingInput.getUnicodeTranslatedSrcFile().getOriginalSrcCode();
        this.sortedAnnotationSrcFragmentsByGroupSrcStart =
                printingInput.getSortedAnnotationSrcFragmentsByGroupSrcStart();
        printingInput
                .getOriginalAnnotationSrcGroups()
                .forEach(group -> this.originalAnnotationSrcGroupsBySrcStart.put(group.getStart(), group));
        this.lineSeparator = detectDominantLineSeparator(this.originalSrcCode);
        this.buffer = new StringBuilder(this.originalSrcCode.length());
    }

    /**
     * Returns the next output character offset.
     * @return current output length
     */
    int getPrintedLength() {
        return buffer.length();
    }

    /**
     * Copies a fragment with its indentation and one final line separator.
     * @param start first original source offset
     * @param end inclusive final original source offset, with {@code start - 1} denoting an empty range
     * @return whether the fragment contained non-whitespace text
     */
    boolean printFragment(int start, int end) {
        try {
            int endExclusive = end + 1;
            int indentationStart = findContentStartWithIndentation(start, endExclusive, originalSrcCode);
            if (indentationStart > end) {
                return false;
            }
            // Interior whitespace belongs to the fragment; surrounding gaps belong to its container.
            int fragmentEndExclusive = findContentEndExclusive(start, endExclusive, originalSrcCode);
            printSrcRange(indentationStart, fragmentEndExclusive);
            writeln();
            return true;
        } catch (IndexOutOfBoundsException exception) {
            throw new IllegalStateException(
                    "Invalid source fragment range: start=" + start + ", end=" + end + ", sourceLength="
                            + originalSrcCode.length(),
                    exception);
        }
    }

    /**
     * Prints a group comment with the following member's original indentation.
     * @param memberStart member's original source offset
     * @param groupHeader comment content
     */
    void printGroupHeader(int memberStart, @NonNull String groupHeader) {
        buffer.append(originalSrcCode, findIndentationStart(memberStart, originalSrcCode), memberStart)
                .append("// ")
                .append(groupHeader);
        writeln();
    }

    /**
     * Copies a source range, applying selected orders to the annotation groups wholly inside it.
     * @param start first original source offset
     * @param endExclusive first original source offset after the range
     */
    void printSrcRange(int start, int endExclusive) {
        int cursor = start;
        for (AnnotationSrcGroup group : originalAnnotationSrcGroupsBySrcStart
                .subMap(start, true, endExclusive, false)
                .values()) {
            if (group.getEndExclusive() > endExclusive) {
                // A slice ending inside a group cannot safely reorder that group independently.
                continue;
            }
            buffer.append(originalSrcCode, cursor, group.getStart())
                    .append(AnnotationSrcGroupRenderer.renderReplacement(
                            group, sortedAnnotationSrcFragmentsByGroupSrcStart.get(group.getStart())));
            cursor = group.getEndExclusive();
        }
        buffer.append(originalSrcCode, cursor, endExclusive);
    }

    /**
     * Copies a nonblank source tail after one blank line, preserving indentation and all remaining text.
     * @param start first original source offset after the last top-level type
     */
    void printTail(int start) {
        int tailStart = findContentStartWithIndentation(start, originalSrcCode.length(), originalSrcCode);
        if (tailStart < originalSrcCode.length()) {
            writeln();
            buffer.append(originalSrcCode, tailStart, originalSrcCode.length());
        }
    }

    /** Appends one detected line separator. */
    void writeln() {
        buffer.append(lineSeparator);
    }

    @NonNull
    @SuppressWarnings({"PMD.AvoidLiteralsInIfCondition", "PMD.AvoidReassigningLoopVariables"})
    private static String detectDominantLineSeparator(String originalSrcCode) {
        if (originalSrcCode.isEmpty()) {
            return System.lineSeparator();
        }

        int crlfCount = 0;
        int lfCount = 0;
        int crCount = 0;

        for (int index = 0; index < originalSrcCode.length(); index++) {
            char currentChar = originalSrcCode.charAt(index);

            if (currentChar == '\r') {
                boolean hasNextChar = (index + 1) < originalSrcCode.length();
                if (hasNextChar && originalSrcCode.charAt(index + 1) == '\n') {
                    crlfCount++;
                    index++; // skip '\n' in CRLF
                } else {
                    crCount++; // classic Mac style: CR only
                }
                continue;
            }

            if (currentChar == '\n') {
                lfCount++; // Unix/macOS modern style: LF only
            }
        }

        return selectDominantLineSeparator(crlfCount, lfCount, crCount);
    }

    @NonNull
    private static String selectDominantLineSeparator(int crlfCount, int lfCount, int crCount) {
        if (crlfCount == 0 && lfCount == 0 && crCount == 0) {
            return System.lineSeparator();
        }

        // Ties preserve the established CRLF > LF > CR precedence.
        if (crlfCount >= lfCount && crlfCount >= crCount) {
            return "\r\n";
        }
        if (lfCount >= crCount) {
            return "\n";
        }
        return "\r";
    }
}
