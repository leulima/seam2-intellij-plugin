package br.com.gigaspace.intellij.seam;

import com.intellij.javaee.el.util.ELImplicitVariable;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiType;
import org.jetbrains.annotations.NotNull;

/**
 * Uma variavel de contexto Seam visivel no EL: um componente (@Name/@Role/components.xml),
 * um @Factory, ou algo outjetado (@Out/@DataModel).
 */
public final class SeamComponent {

    public enum Kind { COMPONENT, ROLE, FACTORY, OUT, DATA_MODEL, XML }

    private final String name;
    private final Kind kind;
    private final PsiElement declaration;
    private final ELImplicitVariable variable;

    SeamComponent(@NotNull String name, @NotNull Kind kind, @NotNull PsiElement declaration, @NotNull PsiType type) {
        this.name = name;
        this.kind = kind;
        this.declaration = declaration;
        // a declaracao (4o arg) e o alvo do Ctrl/Cmd+clique: classe, metodo @Factory, campo @Out ou tag XML
        this.variable = new ELImplicitVariable(declaration, name, type, declaration, ELImplicitVariable.NESTED_RANGE);
    }

    public @NotNull String getName() {
        return name;
    }

    public @NotNull Kind getKind() {
        return kind;
    }

    /** Elemento onde o componente esta declarado (classe, metodo, campo ou tag XML). */
    public @NotNull PsiElement getDeclaration() {
        return declaration;
    }

    /** Variavel EL que representa o componente (tipo = classe/retorno/campo). */
    public @NotNull ELImplicitVariable getVariable() {
        return variable;
    }

    /** Mesmo componente com outro nome (usado para os apelidos dos componentes embutidos). */
    SeamComponent withName(@NotNull String alias) {
        return new SeamComponent(alias, kind, declaration, variable.getType());
    }
}
