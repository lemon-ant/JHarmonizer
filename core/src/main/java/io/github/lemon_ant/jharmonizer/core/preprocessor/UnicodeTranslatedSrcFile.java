// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.core.preprocessor;

import java.nio.file.Path;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NonNull;
import lombok.Value;

/** A Java source file after Unicode escape translation, with original and translated text indexed by UTF-16 offset. */
@Value
@AllArgsConstructor(access = AccessLevel.PACKAGE)
public class UnicodeTranslatedSrcFile {

    @Getter(AccessLevel.NONE)
    @NonNull
    UnicodeEscapeOffsets escapeOffsets;

    /** Original spelling used for Spoon positions, tokenization and source-preserving output. */
    @NonNull
    String originalSrcCode;

    @NonNull
    Path path;

    /** Source text after JLS 3.3 translation, including delimiters, comments and ordinary Java string escapes. */
    @NonNull
    String translatedSrcCode;

    /**
     * Finds the original source boundary corresponding to a translated offset.
     * @param translatedOffset UTF-16 offset in the translated text, including the end-of-file boundary
     * @return corresponding original UTF-16 source offset
     */
    public int findOriginalOffset(int translatedOffset) {
        Objects.checkFromToIndex(0, translatedOffset, translatedSrcCode.length());
        return escapeOffsets.findOriginalOffset(translatedOffset);
    }

    /**
     * Finds the translated boundary corresponding to an original offset.
     * @param originalOffset UTF-16 offset in the original source, including the end-of-file boundary
     * @return corresponding translated UTF-16 offset
     * @throws IllegalArgumentException if the offset falls within an escape spelling
     */
    public int findTranslatedOffset(int originalOffset) {
        Objects.checkFromToIndex(0, originalOffset, originalSrcCode.length());
        return escapeOffsets.findTranslatedOffset(originalOffset);
    }

    /**
     * Reads the translated characters for a half-open range of the original source.
     * @param originalStart first original source offset
     * @param originalEndExclusive original offset immediately after the range
     * @return translated text for the range
     * @throws IllegalArgumentException if either boundary falls within an escape spelling
     * @throws IndexOutOfBoundsException if the range is outside the source or reversed
     */
    @NonNull
    public String readTranslatedRange(int originalStart, int originalEndExclusive) {
        return translatedSrcCode.substring(
                findTranslatedOffset(originalStart), findTranslatedOffset(originalEndExclusive));
    }
}
