// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.core.spoon;

import java.util.List;
import java.util.stream.Stream;
import lombok.NonNull;
import lombok.experimental.UtilityClass;
import org.apache.commons.io.FilenameUtils;
import org.jspecify.annotations.Nullable;
import spoon.reflect.cu.SourcePosition;
import spoon.reflect.declaration.CtAnnotation;
import spoon.reflect.declaration.CtCompilationUnit;
import spoon.reflect.declaration.CtType;
import spoon.reflect.declaration.CtTypeMember;
import spoon.reflect.declaration.ModifierKind;

/** Spoon type operations shared by parsing, sorting, and source printing. */
@UtilityClass
public class SpoonTypeUtils {
    private static final int ONE_ROOT_TYPE = 1;

    /**
     * Finds the earliest start reported by Spoon for the member and its positioned annotations.
     * Taking the minimum also retains any earlier comments within the reported member range.
     * @param member source-positioned type member to inspect
     * @return first source offset including annotations outside the member's reported source range
     */
    // TODO(Spoon 11.5.0): In printer scenario 21-annotation-group-gaps, Spoon reports the start of CommentedAnnotation
    // at "// moves with Bbb", after @Ccc and @Bbb. Copying from that offset would leave both annotations behind.
    // Use the member start directly once its range includes the annotations and any earlier attached comments.
    public static int findEffectiveMemberStart(@NonNull CtTypeMember member) {
        return member.getAnnotations().stream()
                .map(CtAnnotation::getPosition)
                .filter(SourcePosition::isValidPosition)
                .mapToInt(SourcePosition::getSourceStart)
                .reduce(member.getPosition().getSourceStart(), Math::min);
    }

    /**
     * Finds the main type.
     * @param compilationUnit Spoon model of the source file to inspect
     * @return the matching main type
     */
    @Nullable
    public static CtType<?> findMainType(@NonNull CtCompilationUnit compilationUnit) {
        List<CtType<?>> declaredTypes = compilationUnit.getDeclaredTypes();
        if (declaredTypes.size() == ONE_ROOT_TYPE) {
            return declaredTypes.get(0);
        }

        String baseName =
                FilenameUtils.removeExtension(compilationUnit.getFile().getName());
        CtType<?> fileNameMatchType = null;
        for (CtType<?> type : declaredTypes) {
            if (type.hasModifier(ModifierKind.PUBLIC)) {
                // Any java file can contain only one main public class, that is main
                return type;
            }

            // If there is no public class, we fall back to the class that matches the file name by its class name
            if (fileNameMatchType == null && type.getSimpleName().equals(baseName)) {
                fileNameMatchType = type;
            }
        }

        // If name matching was found, then return this matched class, otherwise null
        return fileNameMatchType;
    }

    /**
     * Streams explicit, source-positioned members in their current declaration-list order.
     * @param declaringType source type whose direct members are inspected
     * @return explicit source members, excluding implicit declarations unsupported by the source printer
     */
    @NonNull
    public static Stream<@NonNull CtTypeMember> streamExplicitSrcTypeMembers(@NonNull CtType<?> declaringType) {
        return declaringType.getTypeMembers().stream()
                .filter(typeMember -> typeMember.getPosition() != null
                        && typeMember.getPosition().isValidPosition())
                // TODO(RECORDS_DISABLED): Add record component ordering through CtRecord.getRecordComponents()
                // once the source printer supports reordering the header. Keep generated members excluded:
                // implicit declarations, including record backing fields, have no standalone source text.
                .filter(typeMember -> !typeMember.isImplicit());
    }
}
