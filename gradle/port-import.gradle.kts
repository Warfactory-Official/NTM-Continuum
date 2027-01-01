// World importers for other mods' saves, each its own source root added only on nodes that turn its feature on.
// src/portimport (com.hbm.portimport) is the engine and src/portimport-<loader> its listeners, under
// `feature.port_import`; every source root plugs into it through META-INF/services/com.hbm.portimport.Source, and needs
// it. Nothing outside these roots names them, so turning a flag off and deleting its root removes it; `importBoundary`
// fails the build if anything else refers to them.

val loader = project.name.substringAfterLast('-')
fun flag(name: String) = (findProperty(name) as String?) == "true"

// Feature flag -> its source roots. A port's converter adds one line here.
val sourceRoots = linkedMapOf(
    "feature.de_import" to listOf("deimport"),
    // DE's legacy layer (registry aliases for DE ids in other mods' storage) outlives its converter
    "feature.de_legacy" to listOf("delegacy"),
    "feature.import_neo" to listOf("import-neo"),
    "feature.import_reinhardt" to listOf("import-reinhardt"),
    "feature.import_modernized" to listOf("import-modernized", "import-modernized-$loader"),
    "feature.import_rebirth" to listOf("import-rebirth"),
)
// The converter uses the legacy layer's stack conversion, so it cannot be built without it.
if (flag("feature.de_import") && !flag("feature.de_legacy")) throw GradleException("feature.de_import needs feature.de_legacy")

val roots = mutableListOf<String>()
if (flag("feature.port_import")) roots += listOf("portimport", "portimport-$loader")
for ((feature, names) in sourceRoots) {
    if (!flag(feature)) continue
    if (!flag("feature.port_import")) throw GradleException("$feature needs feature.port_import")
    roots += names
}
val main = the<SourceSetContainer>()["main"]
for (root in roots) {
    main.java.srcDir(rootProject.file("src/$root/java"))
    main.resources.srcDir(rootProject.file("src/$root/resources"))
}

// Each source root lists its own sources; the jar holds one file with all of them.
val serviceName = "META-INF/services/com.hbm.portimport.Source"
val serviceFiles = roots.map { rootProject.file("src/$it/resources/$serviceName") }.filter { it.exists() }
tasks.named<ProcessResources>("processResources") {
    exclude(serviceName)
    inputs.files(serviceFiles)
    doLast {
        if (serviceFiles.isEmpty()) return@doLast
        val out = destinationDir.resolve(serviceName)
        out.parentFile.mkdirs()
        out.writeText(serviceFiles.joinToString("") { it.readText().trimEnd() + "\n" })
        logger.lifecycle("portImportServices: listed ${serviceFiles.size} source file(s)")
    }
}

val importRoot = Regex("portimport(-.*)?|deimport|delegacy|import-.*")
tasks.register("importBoundary") {
    description = "Fails if anything outside the importer roots names the importer, a source or DE's legacy layer."
    val others = rootProject.file("src").listFiles().orEmpty().filter { it.isDirectory && !importRoot.matches(it.name) }
    inputs.files(others.map { fileTree(it) })
    doLast {
        val names = listOf("com.hbm.portimport", "com.hbm.deimport", "hbm_deimport", "com.hbm.delegacy", "hbm_delegacy")
        val hits = others.flatMap { root -> root.walkTopDown().filter { it.isFile }
            .filter { file -> file.readText().let { text -> names.any { text.contains(it) } } }.toList() }
        if (hits.isNotEmpty()) throw GradleException("importer named outside its roots: $hits")
    }
}
tasks.named("check") { dependsOn("importBoundary") }
