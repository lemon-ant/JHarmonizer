// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.core.translator.spoon.annotation;

import io.github.lemon_ant.jharmonizer.core.translator.spoon.annotation.AnnotationSrcGroup.AnnotationGapLayout;
import io.github.lemon_ant.jharmonizer.core.translator.spoon.annotation.AnnotationSrcGroup.AnnotationSrcFragment;
import io.github.lemon_ant.jharmonizer.core.translator.spoon.annotation.AnnotationSrcGroup.AnnotationSrcGap;
import java.util.List;
import lombok.NonNull;
import lombok.experimental.UtilityClass;
import org.jspecify.annotations.Nullable;

/** Renders annotation groups from their source fragments and prepared whitespace layouts. */
@UtilityClass
public class AnnotationSrcGroupRenderer {

    /**
     * Writes the selected fragments into the group's original gap slots. Each gap retains its exact text when
     * its original annotation precedes it. A moved annotation selects a layout by its separator requirement.
     * @param sourceGroup group prepared by the scanner
     * @param annotationOrder selected fragments, or {@code null} to retain the original source text
     * @return complete replacement text for the group's original source range
     * @throws IllegalArgumentException if the selected order has a different number of annotations
     */
    @NonNull
    public static String renderReplacement(
            @NonNull AnnotationSrcGroup sourceGroup, @Nullable List<AnnotationSrcFragment> annotationOrder) {
        if (annotationOrder == null) {
            return sourceGroup.getOriginalSrcCode();
        }
        List<AnnotationSrcGap> sourceGaps = sourceGroup.getAnnotationSrcGapsInSrcOrder();
        if (annotationOrder.size() != sourceGaps.size()) {
            throw new IllegalArgumentException("An annotation order requires exactly one fragment per source gap");
        }
        StringBuilder replacement = new StringBuilder();
        for (int slotIndex = 0; slotIndex < annotationOrder.size(); slotIndex++) {
            AnnotationSrcFragment annotation = annotationOrder.get(slotIndex);
            AnnotationSrcGap gap = sourceGaps.get(slotIndex);
            replacement.append(annotation.getOriginalSrcCode());
            if (annotation.getEndExclusive() == gap.getStart()) {
                // The fragment ends where its own gap starts in the original source.
                replacement.append(gap.getOriginalSrcCode());
                continue;
            }
            // Swapping @A // note\r\n@B\n yields @B\r\n@A // note\n using the LF after B's original slot.
            // Swapping @A // note\r\n@B<space> yields @B\r\n@A // note\r\n using A's own CRLF to end its comment.
            AnnotationGapLayout layout =
                    gap.getMovedLayoutsByRequiredSeparatorCount().get(annotation.getTrailingLineSeparatorCount());
            if (layout.isAnnotationSeparatorsRequired()) {
                replacement.append(annotation.getTrailingLineSeparators());
            }
            replacement.append(layout.getLeadingWhitespace()).append(gap.getContent());
        }
        return replacement.toString();
    }
}
