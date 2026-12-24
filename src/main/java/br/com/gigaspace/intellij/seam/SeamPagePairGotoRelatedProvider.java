package br.com.gigaspace.intellij.seam;

import com.intellij.navigation.GotoRelatedItem;
import com.intellij.navigation.GotoRelatedProvider;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import com.intellij.psi.PsiManager;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.List;

/**
 * Foo.xhtml &lt;-&gt; Foo.page.xml via Navigate &gt; Related Symbol (Ctrl+Cmd+Up no macOS,
 * Ctrl+Alt+Home no Windows/Linux).
 */
public final class SeamPagePairGotoRelatedProvider extends GotoRelatedProvider {

    static final String XHTML = ".xhtml";
    static final String PAGE_XML = ".page.xml";

    @Override
    public @NotNull List<? extends GotoRelatedItem> getItems(@NotNull PsiElement psiElement) {
        PsiFile file = psiElement.getContainingFile();
        if (file == null) return Collections.emptyList();
        VirtualFile vf = file.getOriginalFile().getVirtualFile();
        VirtualFile pair = vf == null ? null : findPair(vf);
        PsiFile pairPsi = pair == null ? null : PsiManager.getInstance(psiElement.getProject()).findFile(pair);
        return pairPsi == null ? Collections.emptyList() : List.of(new GotoRelatedItem(pairPsi, "Seam"));
    }

    static @Nullable VirtualFile findPair(@NotNull VirtualFile file) {
        String name = file.getName();
        String pairName;
        if (name.endsWith(PAGE_XML)) {
            pairName = name.substring(0, name.length() - PAGE_XML.length()) + XHTML;
        } else if (name.endsWith(XHTML)) {
            pairName = name.substring(0, name.length() - XHTML.length()) + PAGE_XML;
        } else {
            return null;
        }
        VirtualFile dir = file.getParent();
        return dir == null ? null : dir.findChild(pairName);
    }
}
