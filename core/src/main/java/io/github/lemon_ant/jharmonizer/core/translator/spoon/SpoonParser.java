// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.core.translator.spoon;

import io.github.lemon_ant.jharmonizer.core.files_handler.SrcFile;
import io.github.lemon_ant.jharmonizer.core.optout.JHarmonizerOptOutResolver;
import io.github.lemon_ant.jharmonizer.core.optout.JHarmonizerOptOuts;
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
     * Parses a Java source file and scans its annotation groups from the original text.
     * @param srcFile the original source file
     * @return parsed source context with the shared AST
     */
    @NonNull
    public static SpoonAstModel parseJavaSrcFile(@NonNull SrcFile srcFile) {
        VirtualFile virtualFile =
                new VirtualFile(srcFile.getSrcCode(), srcFile.getPath().toString());

        Launcher launcher = createPreconfiguredParserLauncher();
        launcher.addInputResource(virtualFile);

        return buildSpoonAstModel(srcFile, launcher);
    }

    @NonNull
    @SuppressWarnings("PMD.AvoidCatchingGenericException")
    private static SpoonAstModel buildSpoonAstModel(SrcFile srcFile, Launcher launcher) {
        try {
            launcher.buildModel();
        } catch (RuntimeException exception) {
            throw new SpoonModelBuildException(
                    srcFile.getPath(),
                    "Cannot build AST model from " + srcFile.getPath() + " with error "
                            + describeModelBuildFailure(exception),
                    exception);
        }
        CtCompilationUnit compilationUnit = extractCompilationUnit(srcFile, launcher);
        CtType<?> mainType = SpoonTypeUtils.findMainType(compilationUnit);
        JHarmonizerOptOuts optOuts = JHarmonizerOptOutResolver.resolve(srcFile, compilationUnit);
        // TODO It doesn't work String originalSrcCode = compilationUnit.getOriginalSourceCode();
        // Investigate why Spoon cannot supply the original source text here.
        String srcCode = srcFile.getSrcCode();
        List<AnnotationSrcGroup> originalAnnotationSrcGroups = AnnotationSourceScanner.scan(srcCode, compilationUnit);
        return SpoonAstModel.builder()
                .originalAnnotationSrcGroups(originalAnnotationSrcGroups)
                .originalMemberOrder(SpoonTypeTreeUtils.streamDeclaredHierarchy(compilationUnit)
                        .toList())
                .compilationUnit(compilationUnit)
                .mainType(mainType)
                .srcCode(srcCode)
                .optOuts(optOuts)
                .path(srcFile.getPath())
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
    private static CtCompilationUnit extractCompilationUnit(@NonNull SrcFile srcFile, Launcher launcher) {
        return launcher.getFactory()
                .CompilationUnit()
                .getOrCreate(srcFile.getPath().toString());
    }
}
