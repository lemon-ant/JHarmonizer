// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.core.translator.spoon.annotation;

import static io.github.lemon_ant.jharmonizer.core.translator.spoon.annotation.SpoonTypeNameUtils.formatCanonicalTypeName;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import lombok.NonNull;
import lombok.experimental.UtilityClass;
import org.jspecify.annotations.Nullable;
import spoon.experimental.CtUnresolvedImport;
import spoon.reflect.declaration.CtCompilationUnit;
import spoon.reflect.declaration.CtImport;
import spoon.reflect.declaration.CtImportKind;
import spoon.reflect.declaration.CtType;
import spoon.reflect.reference.CtTypeMemberWildcardImportReference;
import spoon.reflect.reference.CtTypeReference;

/** Reads import names and shapes from the original Spoon model. */
@UtilityClass
class SpoonImportUtils {

    /**
     * Collects the import facts used for annotation lookup in one source file.
     * @param compilationUnit original Spoon model of the source file
     * @param declaredTypesByCanonicalName source declarations indexed by canonical type name
     * @return read-only import names, static-member blockers, all wildcard imports, and their available source owners
     */
    @NonNull
    @SuppressWarnings("PMD.UseConcurrentHashMap")
    static SpoonTypeImportContext collectTypeImportContext(
            @NonNull CtCompilationUnit compilationUnit, @NonNull Map<String, CtType<?>> declaredTypesByCanonicalName) {
        Set<String> canonicalSingleTypeNames = new HashSet<>();
        Map<String, CtImport> singleTypeImportsBySimpleName = new HashMap<>();
        Set<String> unresolvableStaticMemberSimpleNames = new HashSet<>();
        List<CtImport> wildcardImportsInModelOrder = new ArrayList<>();
        Map<CtImport, CtType<?>> srcOwnerTypesByWildcardImport = new IdentityHashMap<>();
        for (CtImport typeImport : compilationUnit.getImports()) {
            if (isWildcardImport(typeImport)) {
                wildcardImportsInModelOrder.add(typeImport);
                Optional.ofNullable(findSrcOwnerTypeForWildcardImport(declaredTypesByCanonicalName, typeImport))
                        .ifPresent(srcOwnerType -> srcOwnerTypesByWildcardImport.put(typeImport, srcOwnerType));
                continue;
            }
            String canonicalSingleTypeName = extractCanonicalTypeNameFromSingleImport(typeImport);
            if (canonicalSingleTypeName == null) {
                // Wildcards were handled above. These single static imports provide no definite type reference.
                // import static java.lang.Integer.MAX_VALUE;     -> CtFieldReference
                // import static java.util.Collections.emptyList; -> CtExecutableReference
                // import static library.Owner.Tag;               -> CtUnresolvedImport if Owner is unavailable
                // class Base { @interface Deprecated {} }
                // class Owner extends Base { static int Deprecated; }
                // "import static p.Owner.Deprecated;" imports both the field and Base.Deprecated in Java.
                // TODO(Spoon 11.5.0): Spoon finds the field but checks only Owner's directly declared nested
                // types, so this import exposes only a field reference. Keep its name to prevent @Deprecated
                // from being attributed to java.lang.Deprecated. Recheck whether the import also exposes
                // Base.Deprecated on upgrade so the resolver can select the inherited annotation.
                unresolvableStaticMemberSimpleNames.add(extractSimpleNameFromStaticMemberImport(typeImport));
                continue;
            }
            canonicalSingleTypeNames.add(canonicalSingleTypeName);
            String importedSimpleName = canonicalSingleTypeName.substring(canonicalSingleTypeName.lastIndexOf('.') + 1);
            singleTypeImportsBySimpleName.putIfAbsent(importedSimpleName, typeImport);
        }
        return new SpoonTypeImportContext(
                canonicalSingleTypeNames,
                singleTypeImportsBySimpleName,
                srcOwnerTypesByWildcardImport,
                unresolvableStaticMemberSimpleNames,
                wildcardImportsInModelOrder);
    }

    /**
     * Reads a single imported type's name from Spoon's type reference or the canonical spelling of an ordinary import.
     * @param typeImport original parsed import
     * @return the canonical type name, or {@code null} for wildcards, field or method references,
     *         or unresolved static imports
     */
    @Nullable
    static String extractCanonicalTypeNameFromSingleImport(@NonNull CtImport typeImport) {
        if (typeImport.getReference() instanceof CtTypeReference<?> importedType) {
            return formatCanonicalTypeName(importedType);
        }
        if (typeImport instanceof CtUnresolvedImport unresolvedImport
                && !unresolvedImport.isStatic()
                && !isWildcardImport(typeImport)) {
            return unresolvedImport.getUnresolvedReference();
        }
        // Unknown static members can denote types, fields, or methods; they provide no definite type name.
        // Wildcards and resolved non-type references also return null:
        // import java.util.*;                         -> CtPackageReference
        // import static java.lang.annotation.ElementType.*; -> CtTypeMemberWildcardImportReference
        // import static java.lang.Integer.MAX_VALUE;  -> CtFieldReference
        // import static java.util.Collections.emptyList; -> CtExecutableReference
        return null;
    }

    /**
     * Checks whether a parsed import ends in {@code .*}, including static and unresolved imports.
     * @param typeImport original parsed import to inspect
     * @return {@code true} for a wildcard import
     */
    static boolean isWildcardImport(@NonNull CtImport typeImport) {
        return typeImport.getImportKind() == CtImportKind.ALL_TYPES
                || typeImport.getImportKind() == CtImportKind.ALL_STATIC_MEMBERS
                || typeImport instanceof CtUnresolvedImport unresolvedImport
                        && unresolvedImport.getUnresolvedReference().endsWith(".*");
    }

    /** Reads the simple name from a field, method, or unresolved single static import. */
    @NonNull
    private static String extractSimpleNameFromStaticMemberImport(CtImport typeImport) {
        if (typeImport instanceof CtUnresolvedImport unresolvedImport && unresolvedImport.isStatic()) {
            // An unavailable owner can contribute a type, field, or method. For library.Owner.Tag, keep Tag.
            // getReference() is null here. Read Tag from the written name library.Owner.Tag.
            String writtenName = unresolvedImport.getUnresolvedReference();
            return writtenName.substring(writtenName.lastIndexOf('.') + 1);
        }
        CtImportKind importKind = typeImport.getImportKind();
        if (importKind == CtImportKind.FIELD || importKind == CtImportKind.METHOD) {
            return typeImport.getReference().getSimpleName();
        }
        throw new IllegalStateException("Unexpected Java 21 import kind: " + importKind + " for " + typeImport);
    }

    /** Finds an available source owner for an import already classified as a wildcard. */
    @Nullable
    private static CtType<?> findSrcOwnerTypeForWildcardImport(
            Map<String, CtType<?>> declaredTypesByCanonicalName, CtImport wildcardImport) {
        if (wildcardImport.getReference()
                instanceof CtTypeMemberWildcardImportReference wildcardAllStaticTypeMembersImport) {
            // For "import static p.Owner.*;", getDeclaration() returns the class Owner if this file declares it.
            // Annotation lookup can then inspect its nested types, such as Owner.Tag.
            // For "import static java.lang.annotation.ElementType.*;", Spoon recognizes the enum from the JDK,
            // but its declaration is outside this file, so getDeclaration() returns null.
            return wildcardAllStaticTypeMembersImport.getTypeReference().getDeclaration();
        }
        if (wildcardImport instanceof CtUnresolvedImport unresolvedImport) {
            // TODO(Spoon 11.5.0): For "import p.Owner.*;", Spoon looks for a package named p.Owner. When p.Owner
            // is a type declared in this file, the import is a CtUnresolvedImport. Look up the written owner
            // name in this file to find members such as Owner.Tag. Recheck whether the import supplies an owner
            // type reference on upgrade so this lookup can use it directly.
            String writtenName = unresolvedImport.getUnresolvedReference();
            String canonicalOwnerTypeName = writtenName.substring(0, writtenName.length() - ".*".length());
            // A missing entry means this file supplies no type to inspect. Return null in that case.
            return declaredTypesByCanonicalName.get(canonicalOwnerTypeName);
        }
        // The remaining wildcard form is a package import: import java.util.*; -> CtPackageReference.
        // It imports top-level types from a package, so there is no single declaring owner type to return.
        return null;
    }
}
