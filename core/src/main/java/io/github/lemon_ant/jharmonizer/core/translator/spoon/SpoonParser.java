// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.core.translator.spoon;

import io.github.lemon_ant.jharmonizer.core.optout.JHarmonizerOptOutResolver;
import io.github.lemon_ant.jharmonizer.core.optout.JHarmonizerOptOuts;
import io.github.lemon_ant.jharmonizer.core.preprocessor.UnicodeTranslatedSrcFile;
import io.github.lemon_ant.jharmonizer.core.spoon.SpoonTypeUtils;
import io.github.lemon_ant.jharmonizer.core.translator.SpoonModelBuildException;
import io.github.lemon_ant.jharmonizer.core.translator.spoon.annotation.AnnotationSourceScanner;
import io.github.lemon_ant.jharmonizer.core.translator.spoon.annotation.AnnotationSrcGroup;
import java.util.List;
import lombok.NonNull;
import lombok.experimental.UtilityClass;
import spoon.Launcher;
import spoon.reflect.declaration.CtCompilationUnit;
import spoon.reflect.declaration.CtType;
import spoon.support.compiler.VirtualFile;

@UtilityClass
public class SpoonParser {
    private static final int JAVA_VERSION = 21;

    /**
     * Builds the Spoon model from the original source and passes both text representations to lexical consumers.
     * @param unicodeTranslatedSrcFile the prepared file containing both original and translated text
     * @return parsed source context with the shared AST
     */
    @NonNull
    public static SpoonAstModel parseJavaSrcFile(@NonNull UnicodeTranslatedSrcFile unicodeTranslatedSrcFile) {
        // Spoon interprets Unicode escapes itself and reports positions in the original text.
        // TODO(Spoon 11.5.0): CtCompilationUnit.getOriginalSourceCode() lazily reads the path supplied to VirtualFile.
        // A missing file yields null, and an edit on disk can yield text that disagrees with the parsed offsets.
        // Source slices use our in-memory input. Use Spoon's accessor once it returns that input in both cases.
        VirtualFile virtualFile = new VirtualFile(
                unicodeTranslatedSrcFile.getOriginalSrcCode(),
                unicodeTranslatedSrcFile.getPath().toString());

        Launcher launcher = createPreconfiguredParserLauncher();
        launcher.addInputResource(virtualFile);

        return buildSpoonAstModel(unicodeTranslatedSrcFile, launcher);
    }

    @NonNull
    @SuppressWarnings("PMD.AvoidCatchingGenericException")
    private static SpoonAstModel buildSpoonAstModel(
            UnicodeTranslatedSrcFile unicodeTranslatedSrcFile, Launcher launcher) {
        try {
            launcher.buildModel();
        } catch (RuntimeException exception) {
            throw new SpoonModelBuildException(
                    unicodeTranslatedSrcFile.getPath(),
                    "Cannot build AST model from " + unicodeTranslatedSrcFile.getPath() + " with error "
                            + describeModelBuildFailure(exception),
                    exception);
        }
        CtCompilationUnit compilationUnit = extractCompilationUnit(unicodeTranslatedSrcFile, launcher);
        CtType<?> mainType = SpoonTypeUtils.findMainType(compilationUnit);
        JHarmonizerOptOuts optOuts = JHarmonizerOptOutResolver.resolve(unicodeTranslatedSrcFile, compilationUnit);
        List<AnnotationSrcGroup> originalAnnotationSrcGroups =
                AnnotationSourceScanner.scan(unicodeTranslatedSrcFile, compilationUnit);
        return SpoonAstModel.builder()
                .originalAnnotationSrcGroups(originalAnnotationSrcGroups)
                .originalMemberOrder(SpoonTypeTreeUtils.streamTypesAndExplicitMembersInDeclarationOrder(compilationUnit)
                        .toList())
                .compilationUnit(compilationUnit)
                .mainType(mainType)
                .unicodeTranslatedSrcFile(unicodeTranslatedSrcFile)
                .optOuts(optOuts)
                .build();
    }

    /**
     * The Launcher is not a thread-safe and must be initialized for each thread
     *
     * @return preconfigured Launcher to parse a stand-alone Java source file without package directory structure
     */
    @NonNull
    private static Launcher createPreconfiguredParserLauncher() {
        Launcher launcher = new Launcher();
        launcher.getEnvironment().setComplianceLevel(JAVA_VERSION);
        launcher.getEnvironment().setCommentEnabled(true);
        launcher.getEnvironment().setPreviewFeaturesEnabled(false);
        launcher.getEnvironment().setNoClasspath(true);
        launcher.getEnvironment().setAutoImports(true);
        launcher.getEnvironment().setLevel("ERROR");
        return launcher;
    }

    @NonNull
    private static String describeModelBuildFailure(@NonNull RuntimeException exception) {
        String exceptionType = exception.getClass().getSimpleName();
        String exceptionMessage = exception.getMessage();
        if (exceptionMessage == null || exceptionMessage.isBlank()) {
            return exceptionType;
        }
        return exceptionType + ": " + exceptionMessage;
    }

    @NonNull
    private static CtCompilationUnit extractCompilationUnit(
            UnicodeTranslatedSrcFile unicodeTranslatedSrcFile, Launcher launcher) {
        return launcher.getFactory()
                .CompilationUnit()
                .getOrCreate(unicodeTranslatedSrcFile.getPath().toString());
    }
}
