package br.com.gigaspace.intellij.seam;

import com.intellij.javaee.el.impl.ELLanguage;
import com.intellij.lang.injection.MultiHostInjector;
import com.intellij.lang.injection.MultiHostRegistrar;
import com.intellij.openapi.util.TextRange;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import com.intellij.psi.PsiLanguageInjectionHost;
import com.intellij.psi.xml.XmlAttributeValue;
import com.intellij.psi.xml.XmlText;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/**
 * Injeta EL nas expressoes #{...} dos descritores do Seam (Foo.page.xml, pages.xml, components.xml),
 * que para o IntelliJ sao XML comum. Com isso as expressoes ganham navegacao/autocomplete/validacao.
 */
public final class SeamXmlElInjector implements MultiHostInjector {

    @Override
    public void getLanguagesToInject(@NotNull MultiHostRegistrar registrar, @NotNull PsiElement context) {
        if (!(context instanceof PsiLanguageInjectionHost host) || !host.isValidHost()) return;
        PsiFile file = context.getContainingFile();
        if (file == null || !isSeamDescriptor(file.getOriginalFile().getName())) return;

        for (TextRange range : findElRanges(context.getText())) {
            registrar.startInjecting(ELLanguage.INSTANCE)
                    .addPlace(null, null, host, range)
                    .doneInjecting();
        }
    }

    @Override
    public @NotNull List<Class<? extends PsiElement>> elementsToInjectIn() {
        return List.of(XmlAttributeValue.class, XmlText.class);
    }

    static boolean isSeamDescriptor(String fileName) {
        return fileName.endsWith(".page.xml") || fileName.equals("pages.xml") || fileName.equals("components.xml");
    }

    /**
     * Intervalos de cada #{...} (delimitadores inclusos) no texto. Conta chaves aninhadas e ignora
     * chaves dentro de literais de string do EL ('...' ou "...").
     */
    static List<TextRange> findElRanges(String text) {
        List<TextRange> ranges = new ArrayList<>();
        int i = 0;
        while ((i = text.indexOf("#{", i)) >= 0) {
            int depth = 0;
            char quote = 0;
            int end = -1;
            for (int j = i + 1; j < text.length(); j++) {
                char ch = text.charAt(j);
                if (quote != 0) {
                    if (ch == '\\') j++;
                    else if (ch == quote) quote = 0;
                } else if (ch == '\'' || ch == '"') {
                    quote = ch;
                } else if (ch == '{') {
                    depth++;
                } else if (ch == '}' && --depth == 0) {
                    end = j + 1;
                    break;
                }
            }
            if (end < 0) break;
            ranges.add(new TextRange(i, end));
            i = end;
        }
        return ranges;
    }
}
