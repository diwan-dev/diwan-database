// Combined API reference for every module, built in classpath mode so the packages of the
// modules are grouped on one site. Output: build/api (see scripts/publish-api.sh).
val apiModules = listOf("core", "sqlite", "sqlite-jdbc", "pgsql", "eloquent", "android", "testing")
val apiBase = "org.aristonis.diwan.database"

// A source path holding a module-info.java switches javac to module mode, which hides the class
// path; the sources are merged without it so the build stays in classpath mode.
val apiSources = tasks.register<Sync>("apiSources") {
    into(layout.buildDirectory.dir("api-src"))
    exclude("module-info.java")
    apiModules.mapNotNull { findProject(":$it") }.forEach { from(it.layout.projectDirectory.dir("src/main/java")) }
}

tasks.register<Javadoc>("apiDocs") {
    description = "Builds the combined API reference into build/api."
    group = "documentation"

    if (findProject(":android") == null) {
        doFirst {
            throw GradleException(
                "The android module is missing, so the API site would be incomplete. " +
                    "Set ANDROID_HOME to an Android SDK with a platform 28 or later and run again."
            )
        }
    }

    val modules = apiModules.mapNotNull { findProject(":$it") }
    val mainSets = modules.map { it.extensions.getByType<SourceSetContainer>()["main"] }
    modules.forEach { dependsOn(it.tasks.named("classes")) }
    dependsOn(apiSources)
    val sourceDir = layout.buildDirectory.dir("api-src").get().asFile

    setSource(fileTree(sourceDir))
    exclude("**/internal/**")
    classpath = files(mainSets.map { it.compileClasspath }) + files(mainSets.map { it.output })
    modularity.inferModulePath = false
    setDestinationDir(layout.buildDirectory.dir("api").get().asFile)

    val toolchains = project(":core").extensions.getByType<JavaToolchainService>()
    javadocTool = toolchains.javadocToolFor { languageVersion = JavaLanguageVersion.of(21) }

    val title = "Diwan Database ${project.version} API"
    (options as StandardJavadocDocletOptions).apply {
        addPathOption("sourcepath").value = listOf(sourceDir)
        encoding = "UTF-8"
        windowTitle = title
        docTitle = title
        addStringOption("-release", "17")
        addBooleanOption("Xdoclint:all", true)
        addBooleanOption("Xdoclint/package:-$apiBase.internal,-$apiBase.query.internal,"
            + "-$apiBase.schema.internal,-$apiBase.migrations.internal,-$apiBase.eloquent.internal,"
            + "-$apiBase.exception.internal,-$apiBase.eloquent.exception.internal", true)
        addBooleanOption("Werror", true)
        tags("apiNote:a:API Note:", "implSpec:a:Implementation Requirements:", "implNote:a:Implementation Note:")
        addBooleanOption("use", true)
        links("https://docs.oracle.com/en/java/javase/17/docs/api/")
        overview = file("src/api/overview.html").absolutePath
        addStringOption("-add-stylesheet", file("src/api/diwan.css").absolutePath)
        addStringOption("-add-script", file("src/api/switcher.js").absolutePath)
        // Packages of the other modules share the org.aristonis.diwan.database prefix, so core is listed explicitly.
        val core = listOf("", ".config", ".driver*", ".event", ".exception", ".jdbc*", ".manager",
            ".migrations*", ".query*", ".schema*", ".seeding", ".support*", ".values")
            .joinToString(":") { "$apiBase$it" }
        group("Core", core)
        group("SQLite", "$apiBase.sqlite*")
        group("PostgreSQL", "$apiBase.pgsql*")
        group("Eloquent", "$apiBase.eloquent*")
        group("Android", "$apiBase.android*")
        group("Testing", "$apiBase.testing*")
    }
}

// Code-size report: lists main Java files over 500 code lines. It only reports; it never fails the build and
// is not wired into check. The action keeps its values local, so the configuration cache can store the task.
tasks.register("codeSize") {
    group = "verification"
    description = "Lists main Java files over 500 code lines."
    val rootDirectory = rootDir
    val subprojectDirectories = subprojects.map { it.projectDir }
    doLast {
        val limit = 500
        val blockComment = Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL)
        val oversized = subprojectDirectories
            .map { File(it, "src/main/java") }
            .flatMap { sourceRoot -> sourceRoot.walkTopDown().filter { it.isFile && it.extension == "java" }.toList() }
            .map { file ->
                val codeLines = file.readText().replace(blockComment, "").lines().count { line ->
                    val trimmed = line.trim()
                    trimmed.isNotEmpty() && !trimmed.startsWith("//")
                }
                Pair(codeLines, file.relativeTo(rootDirectory).invariantSeparatorsPath)
            }
            .filter { (count, _) -> count > limit }
            .sortedWith(compareByDescending<Pair<Int, String>> { it.first }.thenBy { it.second })
        if (oversized.isEmpty()) {
            println("No main file over $limit code lines")
        }
        oversized.forEach { (count, path) -> println("$count $path") }
    }
}

// About-header check: every Java file must carry its about header. The directories are fixed from the root
// because android is only a project when an Android SDK is present, yet its files must still be checked.
// The checker writes the marker only on success, so a clean tree is up to date on the next run.
val aboutJava = System.getProperty("java.home") + "/bin/java"
val aboutRoot = rootDir
val aboutDirs = listOf("core", "eloquent", "sqlite", "sqlite-jdbc", "pgsql", "testing", "android")
    .flatMap { module ->
        File(aboutRoot, "$module/src").listFiles().orEmpty()
            .map { File(it, "java") }
            .filter { it.isDirectory }
            .map { it.relativeTo(aboutRoot).invariantSeparatorsPath }
            .sorted()
    } + listOf("scripts")
val aboutMarker = layout.buildDirectory.file("about-headers/ok").get().asFile
val aboutSelfTestMarker = layout.buildDirectory.file("about-headers/self-test-ok").get().asFile

tasks.register<Exec>("aboutHeaders") {
    group = "verification"
    description = "Checks the about header of every Java file."
    workingDir = aboutRoot
    aboutDirs.forEach { dir -> inputs.files(fileTree(File(aboutRoot, dir)) { include("**/*.java") }) }
    inputs.file(File(aboutRoot, "scripts/AboutHeaders.java"))
    outputs.file(aboutMarker)
    commandLine(listOf(aboutJava, "scripts/AboutHeaders.java", "--stamp", aboutMarker.absolutePath) + aboutDirs)
}

tasks.register<Exec>("aboutHeadersSelfTest") {
    group = "verification"
    description = "Runs the about-header checker against its fixtures."
    workingDir = aboutRoot
    inputs.file(File(aboutRoot, "scripts/AboutHeaders.java"))
    inputs.dir(File(aboutRoot, "scripts/about-fixtures"))
    outputs.file(aboutSelfTestMarker)
    commandLine(aboutJava, "scripts/AboutHeaders.java", "--stamp", aboutSelfTestMarker.absolutePath,
        "--expect", "scripts/about-fixtures")
}

// Compile classpath, not runtime: the testing module's JUnit API is compile-only, and the API
// listing in scripts/api-diff.sh must load the exact versions the build uses.
listOf("core", "sqlite", "sqlite-jdbc", "pgsql", "eloquent", "testing").forEach { name ->
    project(":$name").tasks.register("apiClasspath") {
        description = "Prints this module's compile classpath."
        val classpath = project(":$name").configurations.getByName("compileClasspath")
        doLast {
            println(classpath.files.joinToString(File.pathSeparator))
        }
    }
}
