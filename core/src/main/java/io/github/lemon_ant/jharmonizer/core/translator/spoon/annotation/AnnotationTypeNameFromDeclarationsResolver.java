// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.core.translator.spoon.annotation;

import static io.github.lemon_ant.jharmonizer.core.translator.spoon.annotation.SpoonTypeInheritanceUtils.findInheritedMemberTypeDeclaration;
import static io.github.lemon_ant.jharmonizer.core.translator.spoon.annotation.SpoonTypeNameUtils.formatCanonicalTypeName;
import static io.github.lemon_ant.jharmonizer.core.translator.spoon.annotation.SpoonTypeNameUtils.startsWithTypeName;

import io.github.lemon_ant.jharmonizer.core.translator.spoon.SpoonTypeTreeUtils;
import io.github.lemon_ant.jharmonizer.core.translator.spoon.annotation.SpoonTypeInheritanceUtils.InheritedMemberTypeLookupResult;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.NonNull;
import org.jspecify.annotations.Nullable;
import spoon.reflect.declaration.CtCompilationUnit;
import spoon.reflect.declaration.CtImport;
import spoon.reflect.declaration.CtPackage;
import spoon.reflect.declaration.CtType;
import spoon.reflect.reference.CtTypeReference;

/** Resolves annotation names through declared and inherited member types in one source file. */
final class AnnotationTypeNameFromDeclarationsResolver {

    /** Original Spoon model used for top-level lookup, package recognition, and source parent identity checks. */
    @NonNull
    private final CtCompilationUnit compilationUnit;

    /** Available source owners indexed by their original imports; an absent entry denotes an unavailable owner. */
    @NonNull
    private final Map<CtImport, CtType<?>> srcOwnerTypesByWildcardImport;

    /** Type declarations checked for range containment, including local and anonymous classes. */
    @NonNull
    private final List<CtType<?>> srcTypes;

    /** All wildcard imports in the order supplied by Spoon. */
    @NonNull
    private final List<CtImport> wildcardImportsInModelOrder;

    /**
     * Collects source types for enclosing-type lookup and retains the wildcard-import facts.
     * @param compilationUnit original Spoon model of the source file
     * @param typeImportContext prepared import facts from the same original source-file model
     */
    AnnotationTypeNameFromDeclarationsResolver(
            @NonNull CtCompilationUnit compilationUnit, @NonNull SpoonTypeImportContext typeImportContext) {
        this.compilationUnit = compilationUnit;
        this.srcTypes = SpoonTypeTreeUtils.collectSrcTypesIncludingLocalAndAnonymousClasses(compilationUnit);
        this.wildcardImportsInModelOrder = typeImportContext.getWildcardImportsInModelOrder();
        this.srcOwnerTypesByWildcardImport = typeImportContext.getSrcOwnerTypesByWildcardImport();
    }

    /**
     * Confirms an annotation-use binding to a source declaration by checking the written path and wildcard imports.
     * An unavailable wildcard import can introduce a type named {@code p}, changing the meaning of {@code @p.Derived.Tag}.
     * @param annotationUseTypeReference original annotation-use binding, if Spoon reported one
     * @param writtenAnnotationTypeName tokenized type name retaining the written qualification
     * @return confirmed canonical annotation name, {@code UNRESOLVED} for a rejected source binding,
     *         or {@code NOT_FOUND} when no binding to this file's declarations exists
     * @throws IllegalStateException if a selected source declaration is not an annotation type
     */
    @NonNull
    CanonicalAnnotationTypeNameLookupResult confirmSrcBoundAnnotationTypeName(
            @Nullable CtTypeReference<?> annotationUseTypeReference, @NonNull String writtenAnnotationTypeName) {
        if (annotationUseTypeReference == null) {
            // Missing use references are reproduced for module, array-dimension, and receiver annotations
            // in Spoon 11.5.0. The separate source scanner still supplies their names and offsets.
            return CanonicalAnnotationTypeNameLookupResult.NOT_FOUND;
        }
        // getDeclaration() limits confirmation to source declarations.
        CtType<?> boundTypeDeclaration = annotationUseTypeReference.getDeclaration();
        if (boundTypeDeclaration == null) {
            // No source declaration to confirm; later stages may still use the reference's name.
            return CanonicalAnnotationTypeNameLookupResult.NOT_FOUND;
        }
        if (hasMatchingSrcDeclaration(formatCanonicalTypeName(annotationUseTypeReference), writtenAnnotationTypeName)) {
            return new CanonicalAnnotationTypeNameLookupResult(boundTypeDeclaration);
        }
        return CanonicalAnnotationTypeNameLookupResult.UNRESOLVED;
    }

    /**
     * Searches enclosing types from inner to outer. An unavailable parent in an inner type can hide an outer match.
     * @param annotationUseSrcStartOffset source offset of the annotation's opening {@code @}
     * @param writtenAnnotationTypeName tokenized type name retaining the written qualification
     * @return canonical annotation name, a blocking unresolved result, or no match in the enclosing types
     * @throws IllegalStateException if a selected source declaration is not an annotation type
     */
    @NonNull
    CanonicalAnnotationTypeNameLookupResult resolveCanonicalAnnotationTypeNameInEnclosingTypes(
            int annotationUseSrcStartOffset, @NonNull String writtenAnnotationTypeName) {
        List<CtType<?>> enclosingTypesInInnerToOuterOrder =
                SpoonTypeTreeUtils.collectEnclosingSrcTypes(srcTypes, annotationUseSrcStartOffset);
        // Any annotation use inside an indexed type's valid Spoon-reported range enters this loop, including
        // ordinary field, method, parameter and type-use annotations; nested types are not required.
        // class Example { @Tag int value; } gives [Example]; inside Outer.Inner the list is [Outer.Inner, Outer].
        // Local/anonymous scopes must precede outer types: their unavailable parents can hide a top-level @Tag.
        // Annotation uses on packages/modules normally give an empty list. Uses on a type qualify only when
        // their '@' offsets are included in its reported range; earlier annotations can precede Spoon's start.
        for (CtType<?> enclosingType : enclosingTypesInInnerToOuterOrder) {
            // In Outer.Inner extends lib.Base, an unavailable Base.Tag can shadow Outer.Tag.
            // Resolve the written path in this scope before moving outward or accepting a later AST binding.
            CanonicalAnnotationTypeNameLookupResult enclosingTypeLookup =
                    resolveCanonicalAnnotationTypeNameFromLookupType(enclosingType, writtenAnnotationTypeName);
            if (enclosingTypeLookup.isTerminal()) {
                return enclosingTypeLookup;
            }
        }
        return CanonicalAnnotationTypeNameLookupResult.NOT_FOUND;
    }

    /**
     * Matches the first written segment to a top-level type, then follows the member path.
     * Package prefixes are interpreted during binding confirmation, after single imports have been checked.
     * @param writtenAnnotationTypeName tokenized type name retaining the written qualification
     * @return canonical annotation name, a blocking unresolved result, or no matching top-level type
     * @throws IllegalStateException if a selected source declaration is not an annotation type
     */
    @NonNull
    CanonicalAnnotationTypeNameLookupResult resolveCanonicalAnnotationTypeNameInSrcRootTypeTrees(
            @NonNull String writtenAnnotationTypeName) {
        Optional<CtType<?>> srcPathRootType = compilationUnit.getDeclaredTypes().stream()
                .filter(srcType -> startsWithTypeName(writtenAnnotationTypeName, srcType.getSimpleName()))
                .findFirst();
        return srcPathRootType
                .map(rootType -> resolveCanonicalAnnotationTypeNameFromLookupType(rootType, writtenAnnotationTypeName))
                .orElse(CanonicalAnnotationTypeNameLookupResult.NOT_FOUND);
    }

    /**
     * Requires a matching declaration through the package-qualified or wildcard-imported path.
     * An unavailable owner, unresolved path, or competing declaration blocks confirmation.
     */
    private boolean hasMatchingSrcDeclaration(String boundTypeName, String writtenAnnotationTypeName) {
        // E.g. @p.Derived.Tag reaches stage 4 because stage 2 matches only simple-name roots.
        // Now establish the source path; this check is name confirmation, not a separate Spoon workaround.
        CanonicalAnnotationTypeNameLookupResult qualifiedLookup =
                resolveCanonicalAnnotationTypeNameInSrcRootTypeTreesWithPackagePrefix(writtenAnnotationTypeName);
        if (qualifiedLookup.isTerminal() && !boundTypeName.equals(qualifiedLookup.getCanonicalAnnotationTypeName())) {
            // A needed unavailable branch has no name; a different declaration cannot confirm this binding.
            return false;
        }
        // Reached for NOT_FOUND (false), or a successful lookup whose canonical name equals boundTypeName (true).
        // The preceding guard rejected UNRESOLVED and name mismatches; wildcard imports still need checking below.
        boolean hasSrcDeclarationMatchingBoundTypeName = qualifiedLookup.isTerminal();
        // Stage 3 handled single imports; a member wildcard can introduce an owner absent from top-level roots:
        // import static p.Owner.*; @Derived.Inner.Tag package p;
        for (CtImport wildcardImport : wildcardImportsInModelOrder) {
            CtType<?> importedOwnerType = srcOwnerTypesByWildcardImport.get(wildcardImport);
            if (importedOwnerType == null) {
                // An unavailable import static lib.Owner.* can introduce type p in @p.Derived.Tag,
                // invalidating a source binding. Stop at that import after checking its preceding owners.
                return false;
            }
            // Wildcard lookup begins with a member of the imported owner.
            CanonicalAnnotationTypeNameLookupResult importedMemberLookup =
                    resolveAnnotationTypeNameInSrcTypeHierarchy(importedOwnerType, writtenAnnotationTypeName, false);
            if (!importedMemberLookup.isTerminal()) {
                continue;
            }
            if (!boundTypeName.equals(importedMemberLookup.getCanonicalAnnotationTypeName())) {
                return false;
            }
            hasSrcDeclarationMatchingBoundTypeName = true;
        }
        return hasSrcDeclarationMatchingBoundTypeName;
    }

    /**
     * Walks the written member path, using inheritance when the current owner has no direct declaration.
     * A missing segment blocks lookup once an owner has matched a prefix, such as {@code Owner.Inner} in
     * {@code Owner.Inner.Tag}. A conclusive miss before any match allows another starting type.
     */
    @NonNull
    private CanonicalAnnotationTypeNameLookupResult resolveAnnotationTypeNameInSrcTypeHierarchy(
            CtType<?> initialLookupType, String relativeAnnotationTypeName, boolean lookupTypeMatchesWrittenPrefix) {
        CtType<?> currentOwnerType = initialLookupType;
        // Tracks matched written-name segments, not merely visited/resolved superclasses.
        // The caller may already have matched and removed the initial owner's prefix, e.g. "Owner.".
        boolean hasMatchedPath = lookupTypeMatchesWrittenPrefix;
        for (String nestedMemberTypeName : relativeAnnotationTypeName.split("\\.")) {
            CtType<?> declaredMemberType = currentOwnerType.getNestedType(nestedMemberTypeName);
            if (declaredMemberType == null) {
                InheritedMemberTypeLookupResult inheritedLookup =
                        findInheritedMemberTypeDeclaration(compilationUnit, currentOwnerType, nestedMemberTypeName);
                if (inheritedLookup.isUnresolved()) {
                    // A required parent is unavailable, or several distinct inherited declarations match.
                    // Even a candidate found on one branch cannot establish a unique result; stop lookup here.
                    return CanonicalAnnotationTypeNameLookupResult.UNRESOLVED;
                }
                // A conclusive lookup returns an inherited source type, or null if no member was found.
                declaredMemberType = inheritedLookup.getDeclaration();
                if (declaredMemberType == null) {
                    // This segment is absent from direct nesting and inherited members.
                    // Unavailable inheritance was handled above; this null means absence, not a missing
                    // declaration.
                    return hasMatchedPath
                            // UNRESOLVED: a prefix such as Owner.Inner in Owner.Inner.Tag already selected an
                            // owner.
                            // Do not replace its missing suffix Tag with a match in another enclosing type or
                            // import.
                            ? CanonicalAnnotationTypeNameLookupResult.UNRESOLVED
                            // NOT_FOUND: this starting type did not match even the first segment of the written
                            // name.
                            // Example: class Outer { @interface Tag {} class Inner { @Tag int value; } }
                            // Lookup in Inner finds no Tag, so the caller can try Outer and resolve Outer.Tag.
                            // The annotation exists; this starting type simply contributes no prefix to its name.
                            : CanonicalAnnotationTypeNameLookupResult.NOT_FOUND;
                }
            }
            // Continue the written path inside the matched direct or inherited member type.
            currentOwnerType = declaredMemberType;
            hasMatchedPath = true;
        }
        return new CanonicalAnnotationTypeNameLookupResult(currentOwnerType);
    }

    /**
     * Resolves the complete annotation name; intermediate owners may be ordinary types.
     */
    @NonNull
    private CanonicalAnnotationTypeNameLookupResult resolveCanonicalAnnotationTypeNameFromLookupType(
            CtType<?> initialLookupType, String writtenAnnotationTypeName) {
        if (writtenAnnotationTypeName.equals(initialLookupType.getSimpleName())) {
            return new CanonicalAnnotationTypeNameLookupResult(initialLookupType);
        }
        String lookupTypePrefix = initialLookupType.getSimpleName() + '.';
        boolean hasMatchedPath = writtenAnnotationTypeName.startsWith(lookupTypePrefix);
        String relativeAnnotationTypeName = hasMatchedPath
                ? writtenAnnotationTypeName.substring(lookupTypePrefix.length())
                : writtenAnnotationTypeName;
        return resolveAnnotationTypeNameInSrcTypeHierarchy(
                initialLookupType, relativeAnnotationTypeName, hasMatchedPath);
    }

    @NonNull
    private CanonicalAnnotationTypeNameLookupResult
            resolveCanonicalAnnotationTypeNameInSrcRootTypeTreesWithPackagePrefix(
                    String writtenPackageQualifiedAnnotationTypeName) {
        CtPackage declaredPackage = compilationUnit.getDeclaredPackage();
        if (declaredPackage == null || declaredPackage.isUnnamedPackage()) {
            return CanonicalAnnotationTypeNameLookupResult.NOT_FOUND;
        }
        String packagePrefix = declaredPackage.getQualifiedName() + '.';
        // Only after import checks: an imported type can itself be named like the package prefix.
        return writtenPackageQualifiedAnnotationTypeName.startsWith(packagePrefix)
                ? resolveCanonicalAnnotationTypeNameInSrcRootTypeTrees(
                        writtenPackageQualifiedAnnotationTypeName.substring(packagePrefix.length()))
                : CanonicalAnnotationTypeNameLookupResult.NOT_FOUND;
    }
}
