package br.com.gigaspace.intellij.seam;

import com.intellij.navigation.ChooseByNameContributorEx;
import com.intellij.navigation.NavigationItem;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import com.intellij.psi.search.GlobalSearchScope;
import com.intellij.util.Processor;
import com.intellij.util.indexing.FindSymbolParameters;
import com.intellij.util.indexing.IdFilter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Componentes Seam pelo nome (ex.: "autenticador", "usuarioLogado") em Navigate &gt; Symbol. */
public final class SeamComponentSymbolContributor implements ChooseByNameContributorEx {

    @Override
    public void processNames(@NotNull Processor<? super String> processor,
                             @NotNull GlobalSearchScope scope,
                             @Nullable IdFilter filter) {
        Project project = scope.getProject();
        if (project == null) return;
        for (String name : SeamComponentModel.getComponents(project).keySet()) {
            if (!processor.process(name)) return;
        }
    }

    @Override
    public void processElementsWithName(@NotNull String name,
                                        @NotNull Processor<? super NavigationItem> processor,
                                        @NotNull FindSymbolParameters parameters) {
        SeamComponent c = SeamComponentModel.findComponent(parameters.getProject(), name);
        if (c == null) return;
        PsiElement decl = c.getDeclaration();
        PsiFile file = decl.getContainingFile();
        VirtualFile vf = file == null ? null : file.getVirtualFile();
        if (decl instanceof NavigationItem item && vf != null && parameters.getSearchScope().contains(vf)) {
            processor.process(item);
        }
    }
}
