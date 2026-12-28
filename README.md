# Seam 2 Support — plugin para IntelliJ IDEA

Plugin escrito do zero sobre a API pública do IntelliJ, para dar suporte a projetos **JBoss Seam 2.x** nas
versões atuais da IDE. O plugin "JBoss Seam" da JetBrains (`com.intellij.seam`) parou na versão 223.7571.182,
compatível só até a 2023.2. Na 2025.x ele é binariamente incompatível: as classes do modelo JAM e da tool window
que ele usa mudaram de assinatura ou foram removidas.

- **Alvo:** IntelliJ IDEA Ultimate 2023.3+ e 2026.x, com o mesmo `.zip` (`since-build=233`, sem teto de versão).
  **Nesta branch** (`compat-2023.3-2025.2`): compila e passa nos testes contra o range completo, mas a resolução
  de EL em `.xhtml` ainda não foi testada manualmente em cada versão major entre 2023.3 e 2025.2 — ver
  [Limitações conhecidas](#limitações-conhecidas).
- **Pacote:** `br.com.gigaspace.intellij.seam`
- **ID do plugin:** `br.com.gigaspace.seam2`

## Download

**[⬇ Baixar a versão mais recente](https://github.com/leulima/seam2-intellij-plugin/releases/latest)**: na página
da release, baixe o arquivo `seam2-intellij-plugin-<versão>.zip` em *Assets*. Não descompacte, a IDE instala o
`.zip` direto (veja [Instalação](#instalação)).

O mesmo `.zip` serve para macOS, Windows e Linux. Versões anteriores ficam em
[Releases](https://github.com/leulima/seam2-intellij-plugin/releases).

## Recursos

| Recurso | Onde |
|---|---|
| Componentes Seam resolvidos no EL: Ctrl/Cmd+clique, autocomplete, sem falsos "Cannot resolve variable" | `.xhtml` (facelets) e descritores do Seam |
| EL (`#{...}`) reconhecido nos descritores do Seam, que para a IDE são XML comum | `*.page.xml`, `pages.xml`, `components.xml` |
| Membros usados pelo container deixam de aparecer como "nunca usados" (`@In`, `@Out`, `@Logger`, `@RequestParameter`, `@DataModel*`, `@Create`, `@Destroy`, `@Observer`, `@Factory`, `@Unwrap`, classes `@Name`) | Java |
| Alternar entre `Foo.xhtml` e `Foo.page.xml` | *Navigate › Related Symbol* (⌃⌘↑ no macOS, Ctrl+Alt+Home no Windows/Linux) |
| Buscar componente pelo nome (`autenticador`, `usuarioLogado`…) | *Navigate › Symbol* (⌥⌘O no macOS, Ctrl+Alt+Shift+N no Windows/Linux) |
| Caminhos de tela viram link: Ctrl/Cmd+clique abre o `.xhtml` (ou a pasta), com autocomplete de caminho e erro se o arquivo não existir. Caminho absoluto é relativo à raiz web, o diretório que contém o `WEB-INF`. `.jsf` resolve para o `.xhtml` de mesmo nome; EL e curingas (`*`) são ignorados | atributos `view-id`, `no-conversation-view-id` e `login-view-id` em `*.page.xml` e `pages.xml` |

### De onde vêm as variáveis de contexto

- Classes anotadas com `@Name`, mais os nomes extras de `@Role`/`@Roles`, inclusive das bibliotecas.
  Os componentes embutidos do Seam (`org.jboss.seam.security.identity` etc.) também ficam acessíveis pelo nome
  curto (`identity`, `messages`, `facesMessages`…), assim como os pacotes declarados em `<import>` no `components.xml`.
- Métodos `@Factory`: o nome é o `value` ou o nome da propriedade do método. O tipo é o retorno, ou o do
  campo de mesmo nome se o método for `void`.
- Campos/getters `@Out` e `@DataModel`.
- Tags com `name="..."` no `components.xml`: o tipo vem do atributo `class`, e
  `managed-persistence-context` vira `EntityManager`.

Se dois componentes tiverem o mesmo nome, vale o primeiro encontrado.

## Build

Funciona em macOS, Windows e Linux. Requisito: JDK 21, que o toolchain do Gradle localiza sozinho. O `.zip`
gerado é o mesmo em qualquer SO e pode ser instalado em qualquer um deles.

macOS / Linux:

```bash
./gradlew test buildPlugin
```

Windows (cmd ou PowerShell):

```bat
gradlew.bat test buildPlugin
```

O resultado fica em `build/distributions/seam2-intellij-plugin-<versão>.zip`.

### Qual IDE é usada como SDK

O build precisa de uma IntelliJ IDEA **Ultimate 2025.3+** (build ≥ 253) para compilar e rodar os testes. A
primeira opção encontrada vence:

1. `-PideaPath=<caminho>` na linha de comando, ou `ideaPath=` no `gradle.properties`
   (veja `gradle.properties.example`);
2. variável de ambiente `IDEA_HOME`;
3. instalações locais nos locais padrão de cada SO, com build ≥ 233. Se houver mais de uma, vence a mais nova
   entre as que têm JBR até o Java 21:

   | SO | Onde procura |
   |---|---|
   | macOS | `/Applications/IntelliJ IDEA*.app`, `~/Applications/IntelliJ IDEA*.app` (Toolbox) |
   | Windows | `%ProgramFiles%\JetBrains\IntelliJ IDEA*`, `%LOCALAPPDATA%\Programs\IntelliJ IDEA*` e `%LOCALAPPDATA%\JetBrains\Toolbox\apps\…` (Toolbox) |
   | Linux | `/opt/idea*`, `/opt/intellij-idea*`, `~/.local/share/JetBrains/Toolbox/apps/…` (Toolbox), `~/apps/…`, `/snap/intellij-idea-ultimate/current` |

4. nenhuma encontrada: **baixa** a IntelliJ IDEA 2025.3 do repositório da JetBrains. São cerca de 1 GB na
   primeira vez, que ficam no cache do Gradle. Para forçar o download mesmo tendo IDE local (útil em CI), use
   `-PdownloadIde=true`. A versão baixada pode ser trocada com `-PplatformVersion=…`.

O início do build mostra qual foi usada, por exemplo `IDE SDK: local /Applications/IntelliJ IDEA.app (build 253)`.
Instalações Community e versões anteriores à 2023.3 (build 233) são ignoradas: o Community não traz o plugin EL
do qual este plugin depende. Também ficam de fora as IDEs com JBR mais novo que o Java 21 do toolchain, como a
2026.x (JBR 25), inclusive quando passadas em `ideaPath`/`IDEA_HOME`. A plataforma delas é compilada para Java 25,
então o `javac` 21 não consegue ler as classes. Compilar com JDK 25 resolveria isso, mas o plugin deixaria de
rodar nas versões mais antigas do range. Por isso o build compila contra a 2025.3 (download padrão) com Java 21,
gerando bytecode no release 17 (`--release 17`, piso assumido para 2023.3/2024.1, que ainda rodam em JBR 17): o
mesmo `.zip` roda do piso do range até a 2026.x. O log mostra cada IDE ignorada e o motivo.

Exemplos de caminho explícito:

```bash
./gradlew buildPlugin -PideaPath="/Applications/IntelliJ IDEA.app"                       # macOS
gradlew.bat buildPlugin -PideaPath="C:\Program Files\JetBrains\IntelliJ IDEA 2025.3"    # Windows
./gradlew buildPlugin -PideaPath=/opt/idea-IU-253.28294.334                              # Linux
```

O `.gitattributes` mantém o `gradlew` com fim de linha LF e o `gradlew.bat` com CRLF, para o wrapper continuar
funcionando quando o repositório é clonado em outro SO.

## Instalação

1. Desative ou remova o plugin antigo "JBoss Seam" (`com.intellij.seam`), se estiver instalado.
2. *Settings › Plugins › ⚙ › Install Plugin from Disk…* e selecione o `.zip` baixado da
   [última release](https://github.com/leulima/seam2-intellij-plugin/releases/latest), ou o gerado pelo build em
   `build/distributions/`. Reinicie a IDE se ela pedir.
3. Para os facelets `.xhtml`, os plugins JSF e EJB (Marketplace) precisam estar instalados e o módulo precisa ter
   facet JSF. Os descritores `.page.xml`/`pages.xml`/`components.xml` não dependem disso.

### Atualizações automáticas

Instalado só pelo `.zip`, o plugin não recebe atualizações, e a IDE avisa "Cannot update plugin. Choose where it
was installed from to receive updates". Para a IDE atualizar o plugin sozinha, cadastre o repositório de plugins
do projeto:

1. *Settings › Plugins › ⚙ › Manage Plugin Repositories…* e adicione
   `https://raw.githubusercontent.com/leulima/seam2-intellij-plugin/main/updatePlugins.xml`.
2. No aviso do plugin, escolha esse repositório como origem.

A partir daí, as versões novas aparecem em *Plugins › Updates* como as de qualquer outro plugin.

### Publicando uma versão nova

1. Suba `version` no `build.gradle.kts` e rode `gradlew test buildPlugin`. O `buildPlugin` também regenera o
   `updatePlugins.xml` na raiz, que aponta para `releases/download/v<versão>/seam2-intellij-plugin-<versão>.zip`.
   Para gerar só o XML, use `gradlew updatePluginsXml`.
2. Crie a release com a tag `v<versão>` e anexe o `.zip` de `build/distributions/`.
3. Só então faça commit e push do `updatePlugins.xml` na `main`. Se fizer antes, a IDE oferece uma versão cujo
   `.zip` ainda não existe.

## Compatibilidade

Verificado com o [IntelliJ Plugin Verifier](https://github.com/JetBrains/intellij-plugin-verifier) contra
IU-253.28294.334, IU-253.33813.55 (2025.3), IU-263.9005.84 (2026.3) e, nesta branch, também IU-231.9392.1 (2023.1,
abaixo do próprio `minBuild=233` mas útil como piso de sanidade): **Compatible** nos quatro casos, sem uso de API
interna, depreciada ou marcada para remoção. **Isso cobre só compatibilidade de API/bytecode** - não substitui o
teste manual de EL em `.xhtml` por versão (ver [Limitações conhecidas](#limitações-conhecidas)), já que o
verifier não pega mudança de comportamento em runtime.
Para verificar contra uma versão nova da IDE, baixe o `verifier-cli-<versão>-all.jar` e aponte para a pasta da
instalação. No macOS é a pasta `Contents` dentro do `.app`; no Windows e no Linux, a raiz da instalação:

```bash
# macOS
java -jar verifier-cli-<versão>-all.jar check-plugin build/distributions/seam2-intellij-plugin-<versão>.zip "/Applications/IntelliJ IDEA.app/Contents" -offline
# Linux
java -jar verifier-cli-<versão>-all.jar check-plugin build/distributions/seam2-intellij-plugin-<versão>.zip /opt/idea-IU-253.28294.334 -offline
```

```bat
:: Windows
java -jar verifier-cli-<versão>-all.jar check-plugin build\distributions\seam2-intellij-plugin-<versão>.zip "C:\Program Files\JetBrains\IntelliJ IDEA 2025.3" -offline
```

## Arquitetura

Todas as classes estão em `src/main/java/br/com/gigaspace/intellij/seam/`:

| Classe | Papel |
|---|---|
| `SeamComponentModel` | Índice em cache de todas as variáveis de contexto, montado com buscas por índice de anotação (`AnnotatedElementsSearch`) mais a leitura dos `components.xml`. O cache é invalidado a cada mudança de PSI ou de classpath. |
| `SeamComponent` | Uma variável de contexto: nome, tipo, declaração (alvo da navegação) e a `ELImplicitVariable` correspondente. |
| `SeamElVariablesProvider` | EP `com.intellij.javaee.el.implicitVariablesProvider` (plugin EL core, bundled). É o mesmo EP que o plugin JSF usa para os managed beans, então vale em qualquer contexto EL. |
| `SeamXmlElInjector` | `MultiHostInjector` que injeta a linguagem EL em cada `#{...}` dos descritores do Seam. |
| `SeamImplicitUsageProvider` | Marca como usados os membros que o container Seam lê, escreve ou chama. |
| `SeamPagePairGotoRelatedProvider` | Navegação entre `Foo.xhtml` e `Foo.page.xml`. |
| `SeamComponentSymbolContributor` | Componentes por nome em *Navigate › Symbol*. |
| `SeamViewIdReferenceContributor` | `FileReferenceSet` nos atributos `*view-id` dos descritores de páginas, com a raiz web como contexto dos caminhos absolutos. |
| `SeamAnnotations` | FQNs das anotações do Seam usadas. |

Dependências declaradas no `plugin.xml`: `com.intellij.modules.platform`, `com.intellij.java` e
`com.intellij.javaee.el`. O plugin não depende do JSF em tempo de compilação.

Testes em `src/test/java/br/com/gigaspace/intellij/seam/SeamPluginTest.java`, com
`LightJavaCodeInsightFixtureTestCase` e stubs das anotações do Seam.

## Limitações conhecidas

- Resolução em `.xhtml` validada só manualmente. O teste automatizado exigiria montar um facet JSF.
- As funções EL do Seam (`s:hasRole(...)`) não são declaradas, então a validação de EL pode marcá-las nos `.page.xml`.
- Sem validação de `components.xml` (atributos/propriedades) e sem editor gráfico de `pages.xml`/pageflow.
- `@In("nome")` ainda não navega até o componente correspondente.
- (branch `compat-2023.3-2025.2`) O range 233-252 compila, passa nos testes e foi verificado com o Plugin
  Verifier, mas a resolução de EL em `.xhtml` ainda não foi testada manualmente em instalações reais de cada
  versão major do intervalo (2023.3, 2024.1, 2024.2, 2024.3, 2025.1, 2025.2). Já aconteceu de uma versão quebrar
  esse fluxo silenciosamente sem nenhum erro no log (ver `com.intellij.javaee.el` no `CLAUDE.md`) - o verifier
  não pega esse tipo de regressão de comportamento, só incompatibilidade de API/bytecode.