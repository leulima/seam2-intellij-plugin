package br.com.gigaspace.intellij.seam;

import com.intellij.javaee.el.ELElementProcessor;
import com.intellij.javaee.el.ELExpressionHolder;
import com.intellij.javaee.el.providers.ElVariablesProvider;
import com.intellij.psi.PsiElement;
import org.jetbrains.annotations.NotNull;

import java.util.Map;

/**
 * Expoe os componentes Seam como variaveis de nivel superior no EL, em qualquer contexto EL
 * (facelets .xhtml e o EL injetado nos XMLs do Seam por {@link SeamXmlElInjector}).
 */
public final class SeamElVariablesProvider extends ElVariablesProvider {

    @Override
    public boolean processImplicitVariables(@NotNull PsiElement element,
                                            ELExpressionHolder holder,
                                            @NotNull ELElementProcessor processor) {
        Map<String, SeamComponent> components = SeamComponentModel.getComponents(element.getProject());
        if (components.isEmpty()) {
            return true;
        }
        String hint = processor.getNameHint();
        if (hint != null) {
            // resolucao de um nome especifico: evita iterar tudo
            SeamComponent c = components.get(hint);
            return c == null || processor.processVariable(c.getVariable());
        }
        for (SeamComponent c : components.values()) {
            if (!processor.processVariable(c.getVariable())) {
                return false;
            }
        }
        return true;
    }
}
