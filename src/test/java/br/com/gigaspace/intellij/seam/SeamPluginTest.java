package br.com.gigaspace.intellij.seam;

import com.intellij.codeInsight.daemon.ImplicitUsageProvider;
import com.intellij.lang.injection.InjectedLanguageManager;
import com.intellij.openapi.util.TextRange;
import com.intellij.psi.*;
import com.intellij.testFramework.fixtures.LightJavaCodeInsightFixtureTestCase;

import java.util.List;
import java.util.Map;

public class SeamPluginTest extends LightJavaCodeInsightFixtureTestCase {

    @Override
    protected void setUp() throws Exception {
        super.setUp();
        // stubs minimos das anotacoes do Seam 2
        String p = "package org.jboss.seam.annotations;\n";
        myFixture.addClass(p + "public @interface Name { String value(); }");
        myFixture.addClass(p + "public @interface Factory { String value() default \"\"; }");
        myFixture.addClass(p + "public @interface Out { String value() default \"\"; boolean required() default true; }");
        myFixture.addClass(p + "public @interface In { String value() default \"\"; }");
        myFixture.addClass(p + "public @interface Logger { }");
        myFixture.addClass(p + "public @interface Create { }");
        myFixture.addClass(p + "public @interface Role { String name(); }");
        myFixture.addClass("package org.jboss.seam.security;\n@org.jboss.seam.annotations.Name(\"org.jboss.seam.security.identity\")\n"
                + "public class Identity { public boolean isLoggedIn() { return true; } }");
        myFixture.addClass("package app; public class Usuario { public String getNome() { return null; } }");
        myFixture.addClass("package app;\nimport org.jboss.seam.annotations.*;\n"
                + "@Name(\"homeAction\") @Role(name = \"outraHome\")\n"
                + "public class HomeAction {\n"
                + "  @In Object injetado;\n"
                + "  @Out(required = false) Usuario usuarioLogado;\n"
                + "  @Logger Object log;\n"
                + "  public void carregarPendencias() {}\n"
                + "  @Create public void init() {}\n"
                + "  @Factory(\"listaTipoDocumento\") public java.util.List<String> lista() { return null; }\n"
                + "  @Factory public java.util.List<String> getCredoras() { return null; }\n"
                + "}");
    }

    public void testModelCollectsAllKindsOfComponents() {
        Map<String, SeamComponent> c = SeamComponentModel.getComponents(getProject());
        assertEquals(SeamComponent.Kind.COMPONENT, c.get("homeAction").getKind());
        assertEquals(SeamComponent.Kind.ROLE, c.get("outraHome").getKind());
        assertEquals(SeamComponent.Kind.OUT, c.get("usuarioLogado").getKind());
        assertEquals("app.Usuario", c.get("usuarioLogado").getVariable().getType().getCanonicalText());
        assertEquals(SeamComponent.Kind.FACTORY, c.get("listaTipoDocumento").getKind());
        assertEquals(SeamComponent.Kind.FACTORY, c.get("credoras").getKind());
        // componente embutido acessivel pelo nome curto
        assertNotNull(c.get("org.jboss.seam.security.identity"));
        assertNotNull(c.get("identity"));
    }

    public void testComponentsXmlNamesAreCollected() {
        myFixture.addFileToProject("WEB-INF/components.xml",
                "<components xmlns=\"http://jboss.com/products/seam/components\" xmlns:persistence=\"x\">\n"
                        + "  <component name=\"meuUsuario\" class=\"app.Usuario\"/>\n"
                        + "  <persistence:managed-persistence-context name=\"entityManager\"/>\n"
                        + "</components>");
        Map<String, SeamComponent> c = SeamComponentModel.getComponents(getProject());
        assertEquals("app.Usuario", c.get("meuUsuario").getVariable().getType().getCanonicalText());
        assertNotNull(c.get("entityManager"));
    }

    public void testElRangesInXmlText() {
        List<TextRange> r = SeamXmlElInjector.findElRanges("\"#{a.b('}')} e #{c[d]}\"");
        assertEquals(2, r.size());
        assertEquals(new TextRange(1, 12), r.get(0));
        assertEquals(new TextRange(15, 22), r.get(1));
        assertEmpty(SeamXmlElInjector.findElRanges("\"#{incompleto\""));
    }

    public void testElIsInjectedInPageXml() {
        myFixture.configureByText("home.page.xml",
                "<page><action execute=\"#{homeAc<caret>tion.carregarPendencias()}\"/></page>");
        assertTrue("EL deveria estar injetado no atributo", caretIsInsideElInjection());
    }

    /** Com o caret dentro de uma injecao, o fixture devolve o proprio arquivo injetado. */
    private boolean caretIsInsideElInjection() {
        PsiFile f = myFixture.getFile();
        return InjectedLanguageManager.getInstance(getProject()).isInjectedFragment(f)
                && "EL".equals(f.getLanguage().getID());
    }

    public void testComponentResolvesInPageXml() {
        myFixture.configureByText("home.page.xml",
                "<page><action execute=\"#{homeAc<caret>tion.carregarPendencias()}\"/></page>");
        PsiReference ref = myFixture.getReferenceAtCaretPositionWithAssertion();
        PsiElement resolved = ref.resolve();
        assertNotNull("homeAction deveria resolver", resolved);
        PsiClass home = myFixture.findClass("app.HomeAction");
        assertEquals(home, resolved.getNavigationElement());
    }

    public void testMethodResolvesInPageXml() {
        myFixture.configureByText("home.page.xml",
                "<page><action execute=\"#{homeAction.carregarPen<caret>dencias()}\"/></page>");
        PsiElement resolved = myFixture.getReferenceAtCaretPositionWithAssertion().resolve();
        assertInstanceOf(resolved, PsiMethod.class);
        assertEquals("carregarPendencias", ((PsiMethod) resolved).getName());
    }

    public void testOutjectedPropertyResolvesInPageXml() {
        myFixture.configureByText("x.page.xml",
                "<page><param name=\"n\" value=\"#{usuarioLogado.no<caret>me}\"/></page>");
        PsiElement resolved = myFixture.getReferenceAtCaretPositionWithAssertion().resolve();
        assertInstanceOf(resolved, PsiMethod.class);
        assertEquals("getNome", ((PsiMethod) resolved).getName());
    }

    public void testCompletionOffersSeamComponents() {
        myFixture.configureByText("x.page.xml", "<page><action execute=\"#{<caret>}\"/></page>");
        myFixture.completeBasic();
        List<String> items = myFixture.getLookupElementStrings();
        assertNotNull(items);
        assertContainsElements(items, "homeAction", "usuarioLogado", "identity", "listaTipoDocumento");
    }

    public void testElNotInjectedInOrdinaryXml() {
        myFixture.configureByText("outro.xml", "<a b=\"#{homeAc<caret>tion}\"/>");
        assertFalse(caretIsInsideElInjection());
    }

    public void testImplicitUsages() {
        PsiClass home = myFixture.findClass("app.HomeAction");
        ImplicitUsageProvider p = new SeamImplicitUsageProvider();
        assertTrue(p.isImplicitUsage(home));
        assertTrue(p.isImplicitWrite(home.findFieldByName("injetado", false)));
        assertTrue(p.isImplicitWrite(home.findFieldByName("log", false)));
        assertTrue(p.isImplicitRead(home.findFieldByName("usuarioLogado", false)));
        assertTrue(p.isImplicitUsage(home.findMethodsByName("init", false)[0]));
        assertFalse(p.isImplicitUsage(home.findMethodsByName("carregarPendencias", false)[0]));
    }

    public void testPagePairNavigation() {
        PsiFile xhtml = myFixture.addFileToProject("pages/home.xhtml", "<html/>");
        PsiFile pageXml = myFixture.addFileToProject("pages/home.page.xml", "<page/>");
        assertEquals(pageXml.getVirtualFile(), SeamPagePairGotoRelatedProvider.findPair(xhtml.getVirtualFile()));
        assertEquals(xhtml.getVirtualFile(), SeamPagePairGotoRelatedProvider.findPair(pageXml.getVirtualFile()));
        assertEquals(1, new SeamPagePairGotoRelatedProvider().getItems(xhtml).size());
    }
}
