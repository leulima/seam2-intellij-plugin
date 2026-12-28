# CLAUDE.md

Orientações para o Claude Code (claude.ai/code) ao trabalhar neste repositório.

## Comunicação

Comunique-se em português. Comentários no código e mensagens de commit também em português (sem acentos nos
fontes Java/Kotlin, seguindo o código existente).

## O que é

Plugin para IntelliJ IDEA **Ultimate 2023.3+ (build 233) ate 2026.x** (um único `.zip`) que dá suporte a JBoss
Seam 2.x. Foi escrito do zero sobre API pública, para substituir o plugin "JBoss Seam" da JetBrains
(`com.intellij.seam`, última versão 223.7571.182, até a 2023.2 = build 232) — `minBuild = 233` fecha essa lacuna
sem sobreposição.

Estende o alvo de 2025.3+ pra 233+ (era limitado à branch `compat-2023.3-2025.2`, já mesclada à `main`). Compila,
os testes passam, e o Plugin Verifier deu `Compatible` tanto contra uma IntelliJ IDEA 2023.1 local (build 231,
abaixo do `minBuild=233` mas da mesma geração de JBR - útil como piso de sanidade) quanto contra a 2026.3
(bytecode `--release 17`, já que 2023.3/2024.1 ainda rodam em JBR 17, confirmado via `jbr/release` dessa mesma
instalação 2023.1). **Validado manualmente (Ctrl+clique/autocomplete de EL em `.xhtml`) na 2024.2.2 (build 242).**
**Ainda falta validar manualmente nas demais versões major do range (233, 241, 243, 251, 252)** — o Plugin
Verifier só pega incompatibilidade de API/bytecode, não mudança de comportamento em runtime (foi assim que passou
despercebido, entre a 2026.2 e a 2026.3, que o `com.intellij.javaee.el` passou a exigir os plugins Jakarta EE
JSF/EJB instalados à parte pra resolver EL em `.xhtml` — sem erro nenhum no log, só parou de navegar).

**Não decompile nem copie código do plugin antigo.** Ele é proprietário da JetBrains, e além disso é
binariamente incompatível com a 2025.x: o Plugin Verifier mostrou `NoSuchMethodError` nos construtores do modelo
JAM (`JamClassMeta`, `JamMethodMeta`…) e a remoção de `JavaeeToolWindowViewBase`. Ler o `plugin.xml` dele para
saber quais recursos existiam é ok.

Projeto consumidor principal: `../c4-app` (Seam 2.2, JSF/RichFaces, ~158 classes `@Name`, ~233 `*.page.xml`).

- Pacote: `br.com.gigaspace.intellij.seam`
- ID do plugin: `br.com.gigaspace.seam2`
- Linguagem: Java 21, sem Kotlin no código do plugin (o Kotlin fica só no `build.gradle.kts`)

## Build e testes

```bash
./gradlew test buildPlugin          # macOS/Linux; no Windows: gradlew.bat test buildPlugin
./gradlew test --tests '*SeamPluginTest.testCompletion*'   # um teste só
```

- O zip sai em `build/distributions/`.
- O `buildPlugin` termina com a task `updatePluginsXml`, que regenera o `updatePlugins.xml` na raiz. É o
  repositório de plugins próprio, lido pela IDE via URL raw do GitHub e apontando para o `.zip` da release
  `v<versão>`. O XML é versionado, mas só deve ir para a `main` depois que a release existir.
- Usa o IntelliJ Platform Gradle Plugin 2.x e o Gradle 9.2 (wrapper).
- A IDE usada como SDK é resolvida em `build.gradle.kts`, nesta ordem: `-PideaPath`, `IDEA_HOME`, locais padrão
  de cada SO (instalador e Toolbox, a mais nova vence) e, por último, download da IU 2025.3 (`-PdownloadIde=true`
  força o download). Só aceita instalação **IU** com build ≥ 233 e JBR até o Java 21 do toolchain
  (`jbr/release`), validada pelo `product-info.json`, que fica em
  `Contents/Resources/` no macOS e na raiz da instalação no Windows/Linux. Community não serve, porque não tem o
  plugin EL.
- **Não compile contra a 2026.x nem suba o toolchain para Java 25.** A plataforma 263 é compilada para Java 25
  (class version 69), e o plugin compilado assim não roda mais na 2025.3. Compilando contra a 2025.3 com Java 21,
  o mesmo `.zip` roda nas duas. A detecção ignora sozinha as IDEs com JBR > 21, e nesta máquina isso faz o build
  baixar a 2025.3. Valide a 2026 com o Plugin Verifier apontado para a instalação local.
- O início do build mostra a IDE escolhida (`IDE SDK: ...`). Confira essa linha antes de investigar erros de
  classpath.
- Se precisar de JDK explícito: `JAVA_HOME=<jdk21>` (no macOS, `/Library/Java/JavaVirtualMachines/graalvm-jdk-21.0.8+12.1/Contents/Home`; no Windows,
  `C:\Developer\Java\jdk-21.0.1-graalvm`, já configurado em `%USERPROFILE%\.gradle\gradle.properties`).
- A JVM dos testes herda as vmoptions da IDE local. Se aparecer saída estranha de um `-javaagent` no log, ela vem
  de lá, não do plugin.

### Plugin Verifier

Rode sempre depois de mexer em API ou subir a versão alvo. O resultado esperado é `Compatible`, sem uso de API
interna ou depreciada.

```bash
java -jar verifier-cli-<versão>-all.jar check-plugin build/distributions/*.zip "<IDE>" -offline
```

- `<IDE>` é `.../IntelliJ IDEA.app/Contents` no macOS (sem o `Contents` ele dá "IDE directory content is
  invalid") e a raiz da instalação no Windows/Linux.
- Jar: `https://packages.jetbrains.team/maven/p/intellij-plugin-verifier/intellij-plugin-verifier/org/jetbrains/intellij/plugins/verifier-cli/<v>/verifier-cli-<v>-all.jar`.
- O verifier não enxerga plugins do Marketplace instalados no diretório do usuário (JSF/EJB). Para o nosso
  plugin isso não importa, porque não dependemos deles.

## Arquitetura

Tudo em `src/main/java/br/com/gigaspace/intellij/seam/`, registrado em `src/main/resources/META-INF/plugin.xml`:

| Classe | Extension point | Papel |
|---|---|---|
| `SeamComponentModel` | — | Índice de variáveis de contexto, cacheado em `CachedValuesManager` e invalidado por `PsiModificationTracker` e `ProjectRootManager`. Usa `AnnotatedElementsSearch` (escopo `allScope`, para pegar também os embutidos do jar do Seam) e lê os `components.xml`. Devolve vazio em dumb mode e em projeto sem Seam. |
| `SeamComponent` | — | Nome, tipo, declaração e `ELImplicitVariable`. |
| `SeamElVariablesProvider` | `javaee.el.implicitVariablesProvider` | Expõe os componentes no EL. Respeita `processor.getNameHint()`. |
| `SeamXmlElInjector` | `multiHostInjector` | Injeta `ELLanguage` em cada `#{...}` de `*.page.xml`, `pages.xml` e `components.xml`, com os delimitadores incluídos no range. |
| `SeamImplicitUsageProvider` | `implicitUsageProvider` | Membros com bijeção ou ciclo de vida do Seam não aparecem como "unused". |
| `SeamPagePairGotoRelatedProvider` | `gotoRelatedProvider` | `Foo.xhtml` ⇄ `Foo.page.xml`. |
| `SeamComponentSymbolContributor` | `gotoSymbolContributor` | Componentes por nome em Navigate › Symbol. |
| `SeamViewIdReferenceContributor` | `psi.referenceContributor` (XML) | `view-id`/`no-conversation-view-id`/`login-view-id` em `*.page.xml`/`pages.xml` viram `FileReferenceSet`. Caminho absoluto: contexto = diretório que contém o `WEB-INF`, encontrado subindo a partir do descritor (sem depender de facet web). Se não houver raiz web, não cria referência, para não marcar erro falso. O último segmento `.jsf` cai para `.xhtml`. EL e `*` são ignorados. |
| `SeamAnnotations` | — | FQNs das anotações. |

Dependências no `plugin.xml`: só `com.intellij.modules.platform`, `com.intellij.java` e `com.intellij.javaee.el`
(bundled). **Não adicione dependência do JSF** (`com.intellij.jsf`): na 2025.3 ele não é bundled, vem do
Marketplace, e o EP de variáveis do EL core já cobre facelets e XML. `until-build` fica em aberto de propósito.

Regras de nome do Seam implementadas no modelo:
- `@Factory` sem `value` usa o nome da propriedade (`getFoo` → `foo`; método que não é getter usa o próprio nome).
  Se o método for `void`, o tipo vem do campo de mesmo nome.
- `@Out`/`@DataModel` sem `value` usam o nome do campo ou da propriedade.
- Nome `org.jboss.seam.x.y` também vale como `y`, porque o Seam importa os pacotes `org.jboss.seam.*`. O mesmo
  vale para os namespaces de `<import>` no `components.xml`.
- Se o nome se repetir, vence o primeiro. Nomes reais têm prioridade sobre os apelidos curtos.

## Gotchas (já custaram tempo)

- **`ELImplicitVariable`: use o construtor de 5 argumentos**
  `(scope, name, type, declaration, ELImplicitVariable.NESTED_RANGE)`. No de 4 argumentos, o 4º é um `PsiFile`
  e vira o alvo da navegação, então o Ctrl/Cmd+clique abre o arquivo em vez da classe ou do método.
- **Nos testes, com o caret dentro de uma injeção, `myFixture.getFile()` devolve o arquivo injetado** (EL), e
  não o XML host. `InjectedLanguageManager.findInjectedElementAt(myFixture.getFile(), …)` então retorna `null`.
  Para checar a injeção use `isInjectedFragment(myFixture.getFile())`, como faz `caretIsInsideElInjection()`.
- **Facelets (`.xhtml`) não viram facelets em teste light.** O plugin JSF exige facet JSF no módulo, e só a classe
  `FacesServlet` no classpath não basta. Por isso a resolução em `.xhtml` não tem teste automatizado e é validada
  manualmente no c4-app. Para cobrir isso, seria preciso um `LightProjectDescriptor` com facet JSF e o plugin
  JSF (Marketplace) no sandbox de teste.
- A busca por anotação depende de índice. Qualquer código novo que consulte o modelo fora de highlighting e
  completion precisa tolerar o vazio em dumb mode.
- Antes de usar uma classe da plataforma, confira se ela é API pública com
  `javap -cp <jar da IDE> <classe>` (os jars ficam em `<IDE>/lib` e `<IDE>/plugins/*/lib`) e rode o Plugin
  Verifier no fim. Evite tudo que for `@ApiStatus.Internal`.

## Limitações / backlog

- Funções EL do Seam (`s:hasRole`…) não são declaradas e podem aparecer como erro nos `.page.xml`.
- Sem validação de `components.xml` e sem editor de `pages.xml`/pageflow.
- `@In("nome")` não navega até o componente.
- Componentes duplicados com tipos diferentes: só o primeiro é exposto.
- Testar manualmente Ctrl+clique/autocomplete de EL em instalações reais de 2023.3, 2024.1, 2024.3, 2025.1 e
  2025.2 (2024.2 já confirmado) antes de considerar o range 233+ fechado — ver nota em "O que é".

## Git

Não há remoto nem CI. Faça commit só quando o usuário pedir. As mensagens são descrições curtas em português.
