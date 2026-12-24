package br.com.gigaspace.intellij.seam;

import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import com.intellij.psi.PsiReference;
import com.intellij.psi.impl.source.resolve.reference.impl.providers.FileReference;
import com.intellij.testFramework.fixtures.BasePlatformTestCase;

import java.util.List;

public class SeamViewIdReferenceTest extends BasePlatformTestCase {

    private PsiFile detalhar;
    private PsiFile manterCredora;

    @Override
    protected void setUp() throws Exception {
        super.setUp();
        myFixture.addFileToProject("webapp/WEB-INF/web.xml", "<web-app/>");
        detalhar = myFixture.addFileToProject("webapp/pages/admin/mensagens/DetalharMensagemCredora.xhtml", "<html/>");
        manterCredora = myFixture.addFileToProject("webapp/pages/admin/credora/ManterCredora.xhtml", "<html/>");
        myFixture.addFileToProject("webapp/home.xhtml", "<html/>");
    }

    /** Cria o descritor com o texto dado (marcador CARET indica a posicao) e devolve o alvo da referencia. */
    private PsiElement resolveAt(String path, String textWithCaret) {
        int offset = textWithCaret.indexOf("CARET");
        PsiFile file = myFixture.addFileToProject(path, textWithCaret.replace("CARET", ""));
        myFixture.configureFromExistingVirtualFile(file.getVirtualFile());
        PsiReference ref = myFixture.getFile().findReferenceAt(offset);
        assertNotNull("deveria haver referencia na posicao", ref);
        return ref.resolve();
    }

    public void testAbsoluteViewIdResolvesFromWebRoot() {
        PsiElement target = resolveAt("webapp/home.page.xml",
                "<page><navigation><rule><redirect view-id=\"/pages/admin/mensagens/DetalharMensagemCredCARETora.xhtml\"/></rule></navigation></page>");
        assertEquals(detalhar, target);
    }

    public void testDirectorySegmentsAreNavigableToo() {
        PsiElement target = resolveAt("webapp/home.page.xml",
                "<page><navigation><rule><redirect view-id=\"/pages/admin/mensCARETagens/DetalharMensagemCredora.xhtml\"/></rule></navigation></page>");
        assertEquals("mensagens", ((com.intellij.psi.PsiDirectory) target).getName());
    }

    public void testNoConversationViewIdInPageRoot() {
        PsiElement target = resolveAt("webapp/pages/admin/mensagens/DetalharMensagemCredora.page.xml",
                "<page no-conversation-view-id=\"/homCARETe.xhtml\"/>");
        assertEquals("home.xhtml", ((PsiFile) target).getName());
    }

    public void testJsfViewIdResolvesToXhtml() {
        PsiElement target = resolveAt("webapp/x.page.xml",
                "<page><navigation><rule><redirect view-id=\"/pages/admin/credora/ManterCreCARETdora.jsf\"/></rule></navigation></page>");
        assertEquals(manterCredora, target);
    }

    public void testPagesXmlInWebInf() {
        PsiElement target = resolveAt("webapp/WEB-INF/pages.xml",
                "<pages login-view-id=\"/homCARETe.xhtml\"/>");
        assertEquals("home.xhtml", ((PsiFile) target).getName());
    }

    public void testMissingFileIsUnresolved() {
        // o erro de digitacao real do c4-app: .xhtm em vez de .xhtml
        PsiElement target = resolveAt("webapp/y.page.xml",
                "<page><navigation><rule><redirect view-id=\"/pages/admin/mensagens/DetalharMensagemCredCARETora.xhtm\"/></rule></navigation></page>");
        assertNull(target);
    }

    public void testElAndWildcardAreNotReferences() {
        for (String v : List.of("#{redirector.viewId}", "*", "/pages/*")) {
            PsiFile file = myFixture.addFileToProject("webapp/z" + Math.abs(v.hashCode()) + ".page.xml",
                    "<page><navigation><rule><redirect view-id=\"" + v + "\"/></rule></navigation></page>");
            myFixture.configureFromExistingVirtualFile(file.getVirtualFile());
            int offset = myFixture.getFile().getText().indexOf(v) + 1;
            PsiReference ref = myFixture.getFile().findReferenceAt(offset);
            assertFalse("nao deveria haver FileReference em " + v, ref instanceof FileReference);
        }
    }

    public void testOrdinaryXmlIsIgnored() {
        PsiFile file = myFixture.addFileToProject("webapp/outro.xml", "<a view-id=\"/home.xhtml\"/>");
        myFixture.configureFromExistingVirtualFile(file.getVirtualFile());
        int offset = myFixture.getFile().getText().indexOf("home");
        assertNull(myFixture.getFile().findReferenceAt(offset));
    }

    public void testPathCompletion() {
        PsiFile file = myFixture.addFileToProject("webapp/c.page.xml", "<page no-conversation-view-id=\"/pages/admin/\"/>");
        myFixture.configureFromExistingVirtualFile(file.getVirtualFile());
        myFixture.getEditor().getCaretModel().moveToOffset(myFixture.getFile().getText().indexOf("admin/") + "admin/".length());
        myFixture.completeBasic();
        List<String> items = myFixture.getLookupElementStrings();
        assertNotNull(items);
        assertContainsElements(items, "mensagens", "credora");
    }
}
