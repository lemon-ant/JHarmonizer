// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.core.config.compiled;

import io.github.lemon_ant.jharmonizer.core.config.unified.AnnotationDescriptor;
import io.github.lemon_ant.jharmonizer.core.config.unified.UnifiedConfig;
import java.util.Comparator;
import java.util.List;
import lombok.NonNull;
import lombok.experimental.UtilityClass;

/**
 * Translates strict Unified configuration into the Compiled runtime model.
 * The Compiled model is branch-free at runtime: each rule-line is compiled into a single predicate.
 * <p>
 * This compiler performs the following steps:
 * - Compiles selector blocks (includes/excludes) into {@link CompiledMemberGroupSelectorBlock}
 * - Maps sorting behavior knobs to {@link CompiledMemberGroup}
 * - Builds a DFS-ordered tree of {@link CompiledMemberGroup} nodes and assigns post-order indexes
 */
@UtilityClass
public class Unified2CompiledModelCompiler {

    /**
     * Compiles the sorting rules and carries over the remaining processing settings.
     * @param unifiedConfig strict unified configuration
     * @return configuration used by the processing flow
     */
    @NonNull
    public static CompiledConfig compile(@NonNull UnifiedConfig unifiedConfig) {
        // TODO Today we only compile the member groups; top-level type ordering may feed into future phases.
        List<CompiledMemberGroup> memberGroups =
                MemberGroupCompiler.compileTopLevelGroups(unifiedConfig.getRootMemberGroups());
        CompiledTopLevelTypesOrdering topLevelTypesOrdering =
                TopLevelTypesOrderingCompiler.compileTopLevelTypesOrdering(unifiedConfig.getTopLevelTypesOrdering());
        Comparator<AnnotationDescriptor> annotationComparator =
                AnnotationOrderingCompiler.compile(unifiedConfig.getAnnotationOrderingRules());

        return CompiledConfig.builder()
                .annotationComparator(annotationComparator)
                .rootMemberGroups(memberGroups)
                .topLevelTypesOrdering(topLevelTypesOrdering)
                .formatting(unifiedConfig.getFormatting())
                .backupsEnabled(unifiedConfig.isBackupsEnabled())
                .processingStatisticsMode(unifiedConfig.getProcessingStatisticsMode())
                .headerLine(unifiedConfig.getHeaderLine())
                .build();
    }
}
