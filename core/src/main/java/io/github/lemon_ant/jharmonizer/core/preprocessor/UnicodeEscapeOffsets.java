// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.core.preprocessor;

import java.util.Arrays;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NonNull;
import lombok.Value;

/** Each entry pairs the ends of one escape. Between entries, the difference between the two offsets is constant. */
@Value
@Getter(AccessLevel.NONE)
class UnicodeEscapeOffsets {

    @NonNull
    static final UnicodeEscapeOffsets EMPTY = new UnicodeEscapeOffsets(new int[0], new int[0]);

    int[] originalEscapeEnds;
    int[] translatedEscapeEnds;

    private static int findLastCompletedEscapeIdx(int[] escapeEnds, int offset) {
        int index = Arrays.binarySearch(escapeEnds, offset);
        return index < 0 ? -index - 2 : index;
    }

    /**
     * Copies the two parallel arrays recorded by the translator. Each index identifies the same escape in both.
     * @param originalEscapeEnds exclusive ends in the original source
     * @param translatedEscapeEnds corresponding exclusive ends in the translated text
     */
    @SuppressWarnings({"PMD.UseVarargs", "PMD.ArrayIsStoredDirectly"})
    UnicodeEscapeOffsets(int[] originalEscapeEnds, int[] translatedEscapeEnds) {
        this.originalEscapeEnds = originalEscapeEnds;
        this.translatedEscapeEnds = translatedEscapeEnds;
    }

    /**
     * Finds the original source boundary corresponding to a translated offset.
     * @param translatedOffset validated UTF-16 boundary in the translated text
     * @return corresponding original UTF-16 source offset
     */
    int findOriginalOffset(int translatedOffset) {
        int previousEscape = findLastCompletedEscapeIdx(translatedEscapeEnds, translatedOffset);
        return translatedOffset + computeOffsetDifference(previousEscape);
    }

    /**
     * Finds the translated boundary corresponding to an original offset.
     * @param originalOffset UTF-16 offset within the original source bounds
     * @return corresponding translated UTF-16 offset
     * @throws IllegalArgumentException if the offset falls within an escape spelling
     */
    int findTranslatedOffset(int originalOffset) {
        int previousEscapeIdx = findLastCompletedEscapeIdx(originalEscapeEnds, originalOffset);
        int translatedOffset = originalOffset - computeOffsetDifference(previousEscapeIdx);
        int nextEscapeIdx = previousEscapeIdx + 1;
        if (nextEscapeIdx < translatedEscapeEnds.length && translatedOffset >= translatedEscapeEnds[nextEscapeIdx]) {
            throw new IllegalArgumentException("Source offset " + originalOffset + " is inside a Unicode escape");
        }
        return translatedOffset;
    }

    private int computeOffsetDifference(int completedEscapeIdx) {
        return completedEscapeIdx < 0
                ? 0
                : originalEscapeEnds[completedEscapeIdx] - translatedEscapeEnds[completedEscapeIdx];
    }
}
