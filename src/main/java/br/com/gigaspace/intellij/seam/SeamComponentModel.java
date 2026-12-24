package br.com.gigaspace.intellij.seam;

import com.intellij.codeInsight.AnnotationUtil;
import com.intellij.openapi.project.DumbService;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.roots.ProjectRootManager;
import com.intellij.openapi.util.text.StringUtil;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.psi.*;
import com.intellij.psi.search.FilenameIndex;
import com.intellij.psi.search.GlobalSearchScope;
import com.intellij.psi.search.searches.AnnotatedElementsSearch;
import com.intellij.psi.util.CachedValueProvider;
import com.intellij.psi.util.CachedValuesManager;
import com.intellij.psi.util.PropertyUtilBase;
import com.intellij.psi.util.PsiModificationTracker;
import com.intellij.psi.xml.XmlFile;
import com.intellij.psi.xml.XmlTag;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;

/**
 * Indice (em cache) de todas as variaveis de contexto Seam do projeto, incluindo as das bibliotecas
 * (o jar do Seam traz os componentes embutidos: identity, messages, facesMessages, conversation...).
 *
 * O cache e invalidado a cada modificacao de PSI ou mudanca de classpath. As buscas sao todas por
 * indice de anotacao, entao recalcular e barato.
 */
public final class SeamComponentModel {

    private static final String SEAM_PREFIX = "org.jboss.seam.";

    /** Tags de components.xml com tipo conhecido mesmo sem atributo class. */
    private static final Map<String, String> XML_TAG_TYPES = Map.of(
            "managed-persistence-context", "javax.persistence.EntityManager",
            "managed-hibernate-session", "org.hibernate.Session");

    private SeamComponentModel() {
    }

    /** Componentes por nome (o primeiro declarado vence em caso de nome repetido). */
    public static @NotNull Map<String, SeamComponent> getComponents(@NotNull Project project) {
        if (DumbService.isDumb(project)) {
            return Collections.emptyMap();
        }
        return CachedValuesManager.getManager(project).getCachedValue(project, () ->
                CachedValueProvider.Result.create(compute(project),
                        PsiModificationTracker.getInstance(project),
                        ProjectRootManager.getInstance(project)));
    }

    public static @Nullable SeamComponent findComponent(@NotNull Project project, @NotNull String name) {
        return getComponents(project).get(name);
    }

    private static Map<String, SeamComponent> compute(Project project) {
        JavaPsiFacade facade = JavaPsiFacade.getInstance(project);
        GlobalSearchScope scope = GlobalSearchScope.allScope(project);
        if (facade.findClass(SeamAnnotations.NAME, scope) == null) {
            return Collections.emptyMap(); // projeto sem Seam no classpath
        }
        Builder b = new Builder(project);
        b.collectNamedClasses(facade, scope);
        b.collectFactories(facade, scope);
        b.collectOutjections(facade, scope, SeamAnnotations.OUT, SeamComponent.Kind.OUT);
        b.collectOutjections(facade, scope, SeamAnnotations.DATA_MODEL, SeamComponent.Kind.DATA_MODEL);
        b.collectComponentsXml();
        b.addShortNames();
        return Collections.unmodifiableMap(b.result);
    }

    private static final class Builder {
        final Project project;
        final PsiElementFactory factory;
        final Map<String, SeamComponent> result = new LinkedHashMap<>();
        /** Pacotes/namespaces importados (components.xml &lt;import&gt;): o nome curto vale no EL. */
        final Set<String> imports = new LinkedHashSet<>();

        Builder(Project project) {
            this.project = project;
            this.factory = JavaPsiFacade.getElementFactory(project);
        }

        void add(String name, SeamComponent.Kind kind, PsiElement declaration, PsiType type) {
            if (StringUtil.isEmptyOrSpaces(name) || result.containsKey(name)) {
                return;
            }
            result.put(name, new SeamComponent(name, kind, declaration, type));
        }

        void collectNamedClasses(JavaPsiFacade facade, GlobalSearchScope scope) {
            PsiClass nameAnno = facade.findClass(SeamAnnotations.NAME, scope);
            if (nameAnno == null) return;
            for (PsiClass c : AnnotatedElementsSearch.searchPsiClasses(nameAnno, scope).findAll()) {
                PsiClassType type = factory.createType(c);
                add(stringValue(c, SeamAnnotations.NAME, "value"), SeamComponent.Kind.COMPONENT, c, type);
                // @Role/@Roles: o mesmo componente acessivel por outros nomes
                PsiAnnotation role = AnnotationUtil.findAnnotation(c, SeamAnnotations.ROLE);
                if (role != null) {
                    add(AnnotationUtil.getStringAttributeValue(role, "name"), SeamComponent.Kind.ROLE, c, type);
                }
                PsiAnnotation roles = AnnotationUtil.findAnnotation(c, SeamAnnotations.ROLES);
                if (roles != null) {
                    for (PsiAnnotationMemberValue v : AnnotationUtil.arrayAttributeValues(roles.findAttributeValue("value"))) {
                        if (v instanceof PsiAnnotation r) {
                            add(AnnotationUtil.getStringAttributeValue(r, "name"), SeamComponent.Kind.ROLE, c, type);
                        }
                    }
                }
            }
        }

        void collectFactories(JavaPsiFacade facade, GlobalSearchScope scope) {
            PsiClass anno = facade.findClass(SeamAnnotations.FACTORY, scope);
            if (anno == null) return;
            for (PsiMethod m : AnnotatedElementsSearch.searchPsiMethods(anno, scope).findAll()) {
                String name = stringValue(m, SeamAnnotations.FACTORY, "value");
                if (StringUtil.isEmpty(name)) {
                    name = propertyOrMethodName(m);
                }
                PsiType type = m.getReturnType();
                if (type == null || PsiTypes.voidType().equals(type)) {
                    // @Factory void: o valor e outjetado por um campo de mesmo nome na classe
                    type = fieldTypeInClass(m.getContainingClass(), name);
                }
                add(name, SeamComponent.Kind.FACTORY, m, type);
            }
        }

        void collectOutjections(JavaPsiFacade facade, GlobalSearchScope scope, String annotationFqn, SeamComponent.Kind kind) {
            PsiClass anno = facade.findClass(annotationFqn, scope);
            if (anno == null) return;
            for (PsiMember member : AnnotatedElementsSearch.searchPsiMembers(anno, scope).findAll()) {
                String name = stringValue(member, annotationFqn, "value");
                PsiType type;
                if (member instanceof PsiField f) {
                    if (StringUtil.isEmpty(name)) name = f.getName();
                    type = f.getType();
                } else if (member instanceof PsiMethod m && m.getReturnType() != null) {
                    if (StringUtil.isEmpty(name)) name = propertyOrMethodName(m);
                    type = m.getReturnType();
                } else {
                    continue;
                }
                add(name, kind, member, type);
            }
        }

        void collectComponentsXml() {
            PsiManager psiManager = PsiManager.getInstance(project);
            Collection<VirtualFile> files = FilenameIndex.getVirtualFilesByName("components.xml", GlobalSearchScope.projectScope(project));
            for (VirtualFile vf : files) {
                if (!(psiManager.findFile(vf) instanceof XmlFile xml)) continue;
                XmlTag root = xml.getRootTag();
                if (root == null || !"components".equals(root.getLocalName())) continue;
                for (XmlTag tag : root.getSubTags()) {
                    if ("import".equals(tag.getLocalName())) {
                        String ns = tag.getValue().getTrimmedText();
                        if (!ns.isEmpty()) imports.add(ns);
                        continue;
                    }
                    String name = tag.getAttributeValue("name");
                    if (StringUtil.isEmptyOrSpaces(name)) continue; // <component class="X"> sem name: vale o @Name de X
                    add(name, SeamComponent.Kind.XML, tag, xmlTagType(tag));
                }
            }
        }

        /**
         * Componentes embutidos tem nome completo (org.jboss.seam.security.identity), mas o Seam importa
         * os pacotes org.jboss.seam.* por padrao, entao no EL eles aparecem pelo nome curto (identity).
         * Vale o mesmo para pacotes declarados em &lt;import&gt; no components.xml.
         */
        void addShortNames() {
            for (SeamComponent c : new ArrayList<>(result.values())) {
                String name = c.getName();
                int dot = name.lastIndexOf('.');
                if (dot <= 0) continue;
                String ns = name.substring(0, dot);
                if (name.startsWith(SEAM_PREFIX) || imports.contains(ns)) {
                    String shortName = name.substring(dot + 1);
                    if (!result.containsKey(shortName)) {
                        result.put(shortName, c.withName(shortName));
                    }
                }
            }
        }

        PsiType xmlTagType(XmlTag tag) {
            String fqn = tag.getAttributeValue("class");
            if (fqn == null) fqn = XML_TAG_TYPES.get(tag.getLocalName());
            if (fqn != null) {
                PsiClass c = JavaPsiFacade.getInstance(project).findClass(fqn.trim(), GlobalSearchScope.allScope(project));
                if (c != null) return factory.createType(c);
            }
            return PsiType.getJavaLangObject(PsiManager.getInstance(project), GlobalSearchScope.allScope(project));
        }

        PsiType fieldTypeInClass(@Nullable PsiClass c, String fieldName) {
            PsiField f = c == null ? null : c.findFieldByName(fieldName, true);
            if (f != null) return f.getType();
            return PsiType.getJavaLangObject(PsiManager.getInstance(project), GlobalSearchScope.allScope(project));
        }
    }

    static @Nullable String stringValue(PsiModifierListOwner owner, String annotationFqn, String attribute) {
        PsiAnnotation a = AnnotationUtil.findAnnotation(owner, annotationFqn);
        return a == null ? null : AnnotationUtil.getStringAttributeValue(a, attribute);
    }

    /** getFoo()/isFoo() -> foo; qualquer outro metodo -> o proprio nome (regra do Seam). */
    static String propertyOrMethodName(PsiMethod m) {
        String p = PropertyUtilBase.getPropertyName(m);
        return p != null ? p : m.getName();
    }
}
