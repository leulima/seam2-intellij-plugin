package br.com.gigaspace.intellij.seam;

import com.intellij.codeInsight.AnnotationUtil;
import com.intellij.codeInsight.daemon.ImplicitUsageProvider;
import com.intellij.psi.*;
import org.jetbrains.annotations.NotNull;

import java.util.Set;

/**
 * Evita falsos "campo/metodo nunca usado": no Seam quem le/escreve esses membros e o container
 * (bijecao, eventos, ciclo de vida), nao o codigo Java.
 */
public final class SeamImplicitUsageProvider implements ImplicitUsageProvider {

    /** Metodos chamados pelo container. */
    private static final Set<String> CALLED_BY_CONTAINER = Set.of(
            SeamAnnotations.CREATE, SeamAnnotations.DESTROY, SeamAnnotations.OBSERVER,
            SeamAnnotations.FACTORY, SeamAnnotations.UNWRAP,
            SeamAnnotations.IN, SeamAnnotations.OUT, SeamAnnotations.DATA_MODEL,
            SeamAnnotations.DATA_MODEL_SELECTION, SeamAnnotations.DATA_MODEL_SELECTION_INDEX,
            SeamAnnotations.REQUEST_PARAMETER);

    /** Campos que o container escreve (injecao). */
    private static final Set<String> WRITTEN_BY_CONTAINER = Set.of(
            SeamAnnotations.IN, SeamAnnotations.LOGGER, SeamAnnotations.REQUEST_PARAMETER,
            SeamAnnotations.DATA_MODEL_SELECTION, SeamAnnotations.DATA_MODEL_SELECTION_INDEX);

    /** Campos que o container le (outjecao). */
    private static final Set<String> READ_BY_CONTAINER = Set.of(
            SeamAnnotations.OUT, SeamAnnotations.DATA_MODEL);

    @Override
    public boolean isImplicitUsage(@NotNull PsiElement element) {
        if (element instanceof PsiClass c) {
            return AnnotationUtil.isAnnotated(c, SeamAnnotations.NAME, 0);
        }
        if (element instanceof PsiMethod m) {
            return AnnotationUtil.isAnnotated(m, CALLED_BY_CONTAINER, 0);
        }
        return false;
    }

    @Override
    public boolean isImplicitRead(@NotNull PsiElement element) {
        return element instanceof PsiField f && AnnotationUtil.isAnnotated(f, READ_BY_CONTAINER, 0);
    }

    @Override
    public boolean isImplicitWrite(@NotNull PsiElement element) {
        return element instanceof PsiField f && AnnotationUtil.isAnnotated(f, WRITTEN_BY_CONTAINER, 0);
    }
}
