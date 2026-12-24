package br.com.gigaspace.intellij.seam;

import com.intellij.openapi.util.TextRange;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.patterns.XmlPatterns;
import com.intellij.psi.*;
import com.intellij.psi.impl.source.resolve.reference.impl.providers.FileReference;
import com.intellij.psi.impl.source.resolve.reference.impl.providers.FileReferenceSet;
import com.intellij.psi.xml.XmlAttribute;
import com.intellij.psi.xml.XmlAttributeValue;
import com.intellij.util.ProcessingContext;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * Transforma em link (Ctrl/Cmd+clique, autocomplete de caminho, erro se o arquivo nao existir) os atributos
 * view-id, no-conversation-view-id e login-view-id dos *.page.xml e pages.xml.
 *
 * Caminho absoluto ("/pages/x.xhtml") e relativo a raiz web: o diretorio que contem o WEB-INF.
 * Um view-id terminado em .jsf resolve para o .xhtml de mesmo nome (mapeamento do FacesServlet).
 */
public final class SeamViewIdReferenceContributor extends PsiReferenceContributor {

    static final List<String> VIEW_ID_ATTRIBUTES = List.of("view-id", "no-conversation-view-id", "login-view-id");

    @Override
    public void registerReferenceProviders(@NotNull PsiReferenceRegistrar registrar) {
        registrar.registerReferenceProvider(
                XmlPatterns.xmlAttributeValue().withLocalName(VIEW_ID_ATTRIBUTES.toArray(String[]::new)),
                new ViewIdReferenceProvider());
    }

    static boolean isPagesDescriptor(String fileName) {
        return fileName.endsWith(".page.xml") || fileName.equals("pages.xml");
    }

    /** Diretorio que contem o WEB-INF, subindo a partir do arquivo. */
    static @Nullable VirtualFile findWebRoot(@Nullable VirtualFile file) {
        for (VirtualFile dir = file == null ? null : file.getParent(); dir != null; dir = dir.getParent()) {
            VirtualFile webInf = dir.findChild("WEB-INF");
            if (webInf != null && webInf.isDirectory()) return dir;
        }
        return null;
    }

    private static final class ViewIdReferenceProvider extends PsiReferenceProvider {
        @Override
        public PsiReference @NotNull [] getReferencesByElement(@NotNull PsiElement element, @NotNull ProcessingContext context) {
            if (!(element instanceof XmlAttributeValue value) || !(value.getParent() instanceof XmlAttribute)) {
                return PsiReference.EMPTY_ARRAY;
            }
            PsiFile file = element.getContainingFile().getOriginalFile();
            if (!isPagesDescriptor(file.getName())) return PsiReference.EMPTY_ARRAY;

            String path = value.getValue();
            // EL (#{...}) e curingas (view-id="*", "/pages/*") nao sao arquivos
            if (path.isBlank() || path.contains("#{") || path.contains("${") || path.contains("*")) {
                return PsiReference.EMPTY_ARRAY;
            }
            PsiDirectory webRoot = webRootOf(file);
            if (path.startsWith("/") && webRoot == null) return PsiReference.EMPTY_ARRAY; // sem raiz web: nao chuta

            int start = value.getValueTextRange().getStartOffset() - value.getTextRange().getStartOffset();
            return new ViewIdReferenceSet(path, element, start, this, webRoot).getAllReferences();
        }

        private static @Nullable PsiDirectory webRootOf(PsiFile file) {
            VirtualFile root = findWebRoot(file.getVirtualFile());
            return root == null ? null : file.getManager().findDirectory(root);
        }
    }

    private static final class ViewIdReferenceSet extends FileReferenceSet {
        private final @Nullable PsiDirectory webRoot;

        ViewIdReferenceSet(String path, PsiElement element, int start, PsiReferenceProvider provider, @Nullable PsiDirectory webRoot) {
            super(path, element, start, provider, true);
            this.webRoot = webRoot;
        }

        @Override
        public @NotNull Collection<PsiFileSystemItem> computeDefaultContexts() {
            if (isAbsolutePathReference()) {
                return webRoot == null ? Collections.emptyList() : List.of(webRoot);
            }
            return super.computeDefaultContexts(); // relativo: ao diretorio do proprio descritor
        }

        @Override
        public FileReference createFileReference(TextRange range, int index, String text) {
            return new JsfAwareFileReference(this, range, index, text);
        }
    }

    /** Ultimo segmento "Foo.jsf" tambem resolve para "Foo.xhtml". */
    private static final class JsfAwareFileReference extends FileReference {
        JsfAwareFileReference(FileReferenceSet set, TextRange range, int index, String text) {
            super(set, range, index, text);
        }

        @Override
        protected ResolveResult @NotNull [] innerResolve(boolean caseSensitive, @NotNull PsiFile containingFile) {
            ResolveResult[] results = super.innerResolve(caseSensitive, containingFile);
            String text = getText();
            if (results.length > 0 || !isLast() || !text.endsWith(".jsf")) return results;

            String xhtml = text.substring(0, text.length() - ".jsf".length()) + ".xhtml";
            for (PsiFileSystemItem ctx : getContexts()) {
                if (ctx instanceof PsiDirectory dir) {
                    PsiFile target = dir.findFile(xhtml);
                    if (target != null) return new ResolveResult[]{new PsiElementResolveResult(target)};
                }
            }
            return results;
        }
    }
}
