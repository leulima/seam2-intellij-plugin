import org.jetbrains.intellij.platform.gradle.TestFrameworkType

plugins {
    id("java")
    id("org.jetbrains.intellij.platform") version "2.20.1"
}

group = "br.com.gigaspace"
version = "0.2.0"

// ---------------------------------------------------------------------------------------------
// IDE usada como SDK para compilar/testar (macOS, Windows e Linux).
//
// Ordem de resolucao - a primeira que existir, for >= minBuild e tiver JBR ate o Java do toolchain
// ($javaVersion) vence. IDEs mais novas que o toolchain (2026.x, JBR 25) ficam de fora: a plataforma
// delas e compilada para Java 25, o javac 21 nao le essas classes, e compilar com JDK 25 tiraria o
// suporte as IDEs mais antigas do range.
//   1. -PideaPath=... (ou ideaPath=... no gradle.properties)
//   2. variavel de ambiente IDEA_HOME
//   3. locais de instalacao padrao do SO (instalador oficial e JetBrains Toolbox)
//   4. nenhuma encontrada (ou -PdownloadIde=true): baixa a IntelliJ IDEA $platformVersion (~1 GB,
//      fica no cache do Gradle)
//
// minBuild = 233 (2023.3) fecha, sem lacuna, a partir de onde o plugin antigo "JBoss Seam" da
// JetBrains parou (compativel ate a 2023.2 = build 232). O piso de bytecode ($bytecodeRelease)
// precisa ser o JBR mais antigo entre minBuild e as IDEs mais novas suportadas - hoje isso e Java 17
// (2023.3/2024.1 ainda rodam em JBR 17; 2024.2 em diante ja usa JBR 21). ISSO PRECISA SER CONFIRMADO
// por versao: o javac/Plugin Verifier so pegam incompatibilidade de API/bytecode, nao mudanca de
// comportamento em runtime (ex.: o com.intellij.javaee.el passou a exigir os plugins Jakarta EE
// JSF/EJB instalados a parte entre a 2026.2 e a 2026.3 - sem erro nenhum no log, so parou de navegar).
// Precisa testar manualmente a resolucao de EL em cada versao major do range, nao so rodar o verifier.
// ---------------------------------------------------------------------------------------------
val platformVersion = providers.gradleProperty("platformVersion").getOrElse("2025.3")
val minBuild = 233
val javaVersion = 21
val bytecodeRelease = 17 // piso assumido p/ 233-241 (JBR 17) - confirmar manualmente, ver comentario acima

val isMac = System.getProperty("os.name").lowercase().contains("mac")
val isWindows = System.getProperty("os.name").lowercase().contains("windows")
val userHome = File(System.getProperty("user.home"))

/** product-info.json fica em Contents/Resources no macOS e na raiz da instalacao no Windows/Linux. */
fun productInfo(ide: File): File =
    if (ide.name.endsWith(".app")) File(ide, "Contents/Resources/product-info.json") else File(ide, "product-info.json")

/** Build da IDE (ex.: 253 de "253.28294.334"), ou null se o diretorio nao for uma instalacao IntelliJ IDEA. */
fun ideBuild(ide: File): Int? {
    val info = productInfo(ide)
    if (!info.isFile) return null
    val text = info.readText()
    // so Ultimate (IU): o Community nao traz o plugin EL (com.intellij.javaee.el)
    if (!Regex("\"productCode\"\\s*:\\s*\"IU\"").containsMatchIn(text)) return null
    return Regex("\"buildNumber\"\\s*:\\s*\"(\\d+)").find(text)?.groupValues?.get(1)?.toIntOrNull()
}

/** Build completo como lista comparavel (253.30000.1 > 253.28294.334). */
fun ideFullBuild(ide: File): List<Int> {
    val info = productInfo(ide)
    if (!info.isFile) return emptyList()
    val full = Regex("\"buildNumber\"\\s*:\\s*\"([\\d.]+)").find(info.readText())?.groupValues?.get(1) ?: return emptyList()
    return full.split('.').mapNotNull { it.toIntOrNull() }
}

val buildComparator = Comparator<List<Int>> { a, b ->
    (0 until maxOf(a.size, b.size)).map { (a.getOrNull(it) ?: 0).compareTo(b.getOrNull(it) ?: 0) }.firstOrNull { it != 0 } ?: 0
}

/** Versao major do JBR embutido na IDE (ex.: 25 de JAVA_VERSION="25.0.5.1"), ou null se nao achar. */
fun ideJavaVersion(ide: File): Int? =
    listOf(File(ide, "jbr/release"), File(ide, "Contents/jbr/Contents/Home/release"))
        .firstOrNull { it.isFile }
        ?.readText()
        ?.let { Regex("JAVA_VERSION=\"(\\d+)").find(it)?.groupValues?.get(1)?.toIntOrNull() }

/** Motivo para nao usar a IDE como SDK, ou null se ela serve. */
fun unusableReason(ide: File): String? {
    val build = ideBuild(ide) ?: return "nao e uma IntelliJ IDEA Ultimate"
    if (build < minBuild) return "build $build < $minBuild"
    val jbr = ideJavaVersion(ide)
    if (jbr != null && jbr > javaVersion) return "JBR $jbr > Java $javaVersion do toolchain"
    return null
}

fun isUsableIde(ide: File): Boolean = unusableReason(ide) == null

/** O proprio diretorio, se for uma IDE, ou IDEs ate [depth] niveis abaixo dele (Toolbox aninha por canal/versao). */
fun findIdes(dir: File, depth: Int): List<File> {
    if (!dir.isDirectory) return emptyList()
    if (productInfo(dir).isFile) return listOf(dir)
    if (depth == 0) return emptyList()
    return dir.listFiles().orEmpty().filter { it.isDirectory }.flatMap { findIdes(it, depth - 1) }
}

/** Subdiretorios de [parent] cujo nome comeca com algum dos [prefixes]. */
fun childrenStartingWith(parent: File, vararg prefixes: String): List<File> =
    parent.listFiles().orEmpty().filter { f -> prefixes.any { f.name.startsWith(it, ignoreCase = true) } }

fun defaultIdeCandidates(): List<File> = when {
    isMac -> listOf(File("/Applications"), File(userHome, "Applications"))
        .flatMap { childrenStartingWith(it, "IntelliJ IDEA") }
        .filter { it.name.endsWith(".app") }

    isWindows -> listOfNotNull(
        System.getenv("ProgramFiles")?.let { File(it, "JetBrains") },
        System.getenv("LOCALAPPDATA")?.let { File(it, "Programs") },          // Toolbox
        System.getenv("LOCALAPPDATA")?.let { File(it, "JetBrains/Toolbox/apps") },
    ).flatMap { childrenStartingWith(it, "IntelliJ IDEA", "intellij-idea", "IDEA-U") }
        .flatMap { findIdes(it, 3) }

    else -> (
        listOf(File("/opt"), File(userHome, ".local/share/JetBrains/Toolbox/apps"), File(userHome, "apps"))
            .flatMap { childrenStartingWith(it, "idea", "intellij-idea", "IntelliJ IDEA", "IDEA-U") }
            + listOf(File("/snap/intellij-idea-ultimate/current"), File("/snap/intellij-idea/current"))
        ).flatMap { findIdes(it, 3) }
}

val forceDownload = providers.gradleProperty("downloadIde").map(String::toBoolean).getOrElse(false)

val localIde: File? = run {
    if (forceDownload) return@run null
    val explicit = providers.gradleProperty("ideaPath").orNull ?: System.getenv("IDEA_HOME")
    if (explicit != null) {
        val f = File(explicit)
        val reason = unusableReason(f) ?: return@run f
        logger.warn("ideaPath/IDEA_HOME '$explicit' ignorada ($reason) - procurando nos locais padrao")
    }
    val (usable, skipped) = defaultIdeCandidates().partition(::isUsableIde)
    skipped.filter { ideBuild(it) != null }.forEach { logger.lifecycle("IDE SDK: ignorando ${it.absolutePath} (${unusableReason(it)})") }
    // a mais nova primeiro
    usable.maxWithOrNull(compareBy(buildComparator) { ideFullBuild(it) })
}

logger.lifecycle(
    if (localIde != null) "IDE SDK: local ${localIde.absolutePath} (build ${ideBuild(localIde)})"
    else if (forceDownload) "IDE SDK: download IntelliJ IDEA $platformVersion (-PdownloadIde=true)"
    else "IDE SDK: download IntelliJ IDEA $platformVersion (nenhuma instalacao local ${minBuild}+ com JBR ate $javaVersion encontrada)"
)

repositories {
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

dependencies {
    intellijPlatform {
        if (localIde != null) local(localIde.absolutePath) else create("IU", platformVersion)
        bundledPlugins("com.intellij.java", "com.intellij.javaee.el")
        testFramework(TestFrameworkType.Platform)
        testFramework(TestFrameworkType.Plugin.Java)
    }
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.opentest4j:opentest4j:1.3.0")
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(javaVersion)
    }
}

// Gera bytecode no piso ($bytecodeRelease) em vez do toolchain ($javaVersion), pra carregar tambem no
// JBR mais antigo suportado. javac 21 cross-compila pra --release 17 normalmente.
tasks.withType<JavaCompile> {
    options.release.set(bytecodeRelease)
}

intellijPlatform {
    buildSearchableOptions = false
    pluginConfiguration {
        ideaVersion {
            sinceBuild = "$minBuild"
            // sem teto: so usa API publica, entao deve continuar funcionando nas proximas versoes
            untilBuild = provider { null }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Repositorio de plugins proprio: gera updatePlugins.xml na raiz do projeto, apontando para o .zip
// da release do GitHub (tag v<versao>). A IDE le esse arquivo pela URL raw (cadastrada em
// Settings > Plugins > Manage Plugin Repositories) e oferece a atualizacao sozinha.
// Roda junto com o buildPlugin. Faca commit/push do XML so depois de publicar a release, senao a
// IDE oferece uma versao cujo .zip ainda nao existe.
// ---------------------------------------------------------------------------------------------
val githubRepo = "leulima/seam2-intellij-plugin"

val updatePluginsXml by tasks.registering {
    group = "intellij platform"
    description = "Gera updatePlugins.xml (repositorio de plugins proprio) para a versao atual."

    val pluginId = "br.com.gigaspace.seam2"
    val pluginVersion = project.version.toString()
    val zipName = "${project.name}-$pluginVersion.zip"
    val zipUrl = "https://github.com/$githubRepo/releases/download/v$pluginVersion/$zipName"
    val since = minBuild.toString()
    val outFile = layout.projectDirectory.file("updatePlugins.xml")

    inputs.property("pluginVersion", pluginVersion)
    inputs.property("zipUrl", zipUrl)
    inputs.property("sinceBuild", since)
    outputs.file(outFile)

    doLast {
        outFile.asFile.writeText(
            """
            |<?xml version="1.0" encoding="UTF-8"?>
            |<!-- Gerado por ./gradlew updatePluginsXml (roda junto com buildPlugin). Nao edite a mao. -->
            |<plugins>
            |    <plugin id="$pluginId" url="$zipUrl" version="$pluginVersion">
            |        <idea-version since-build="$since"/>
            |    </plugin>
            |</plugins>
            |""".trimMargin()
        )
    }
}

tasks.named("buildPlugin") {
    finalizedBy(updatePluginsXml)
}
