plugins {
    id("java-library")
    id("net.neoforged.moddev.legacyforge") version "2.0.141"
}

fun prop(name: String): String = property(name) as String
fun propOrNull(name: String): String? = (findProperty(name) as String?)?.takeIf { it.isNotBlank() }

val mcVersion = stonecutter.current.version
apply(from = rootProject.file("../Golem-Core/gradle/mod/gemrender-local.gradle.kts"))
val localGemRender = extra.properties["golem.gemrender.local"]
val javaVersion = prop("java_version").toInt()
val modId = prop("mod.id")

group = prop("mod.group")
version = "${prop("mod.version")}+$mcVersion"
base.archivesName = "$modId-forge"

java { toolchain.languageVersion = JavaLanguageVersion.of(javaVersion) }

sourceSets["main"].java {
    exclude("com/hbm/platform/fabric/**", "com/hbm/platform/neoforge/**")
}

legacyForge {
    version = prop("deps.forge")
    runs {
        configureEach {
            systemProperty("forge.enabledGameTestNamespaces", modId)
            ideName = "Forge ${name.replaceFirstChar { it.uppercase() }} ($mcVersion)"
        }
        register("client") {
            client()
            gameDirectory = file("runs/client")
            // `-PquickPlayWorld=<save name>` joins a singleplayer world straight from launch. JEI does
            // not build its runtime — categories, recipes, catalysts — at the title screen, so a plain
            // runClient can only ever prove that JEI loaded, never that this mod's plugin registered
            // anything. This is the difference between "no errors" and an actual positive signal.
            propOrNull("quickPlayWorld")?.let { programArguments.addAll("--quickPlaySingleplayer", it) }
        }
        register("data") {
            data()
            gameDirectory = file("runs/data")
            programArguments.addAll(
                "--mod", modId,
                "--all",
                "--output", file("src/generated/resources").absolutePath,
                "--existing", rootProject.file("src/main/resources").absolutePath,
            )
        }
        register("server") {
            server()
            gameDirectory = file("runs/server")
        }
        // Headless GameTest runner: `gradlew :1.20.1-forge:runGameTestServer` executes every hbm:* test
        // through Golem's @GameTestGenerator (the pre-1.21.4 framework discovers tests by reflection).
        register("gameTestServer") {
            type = "gameTestServer"
            gameDirectory = file("runs/gametest")
            // -Pgametest.filter=<regex> runs only the matching test ids (see Golem's GameTests.addLegacy).
            jvmArgument("-Dgolem.gametest.filter=${providers.gradleProperty("gametest.filter").orElse("").get()}")
        }
    }
    mods {
        register(modId) { sourceSet(sourceSets["main"]) }
    }
}

sourceSets["main"].resources.srcDir("src/generated/resources")

// The legacy GameTest server writes fresh level data but reuses whatever region files the previous run
// left in runs/gametest/world, so craters, fills and ash from earlier runs sit under the new plots and
// tests fail on ground they never touched. Start every run from an empty world, as 26.1's runner does.
tasks.matching { it.name == "runGameTestServer" }.configureEach {
    doFirst {
        delete(layout.projectDirectory.dir("runs/gametest/world"))
        // Forge's GameTestMain is the dedicated-server main with a test hook, so the world comes from
        // server.properties rather than from vanilla's FLAT preset: without this line the plots sit 125
        // blocks under normal terrain (a sat link found grass at y=65 in its sky column, and the crater
        // benchmark carved 24,000 blocks of hillside).
        val properties = layout.projectDirectory.file("runs/gametest/server.properties").asFile
        properties.parentFile.mkdirs()
        val lines = if (properties.exists()) properties.readLines().filterNot {
            it.startsWith("level-type=") || it.startsWith("level-seed=") || it.startsWith("max-tick-time=")
        } else emptyList()
        properties.writeText((lines + listOf("level-type=minecraft:flat", "level-seed=0", "max-tick-time=-1"))
            .joinToString(System.lineSeparator()) + System.lineSeparator())
    }
}

// A one-off smoke launch must not leave Quick Play in ModDev's cached argument file.
tasks.matching { it.name == "prepareClientRun" }.configureEach {
    inputs.property("hbmQuickPlayWorld", providers.gradleProperty("quickPlayWorld").orElse(""))
}

repositories {
    mavenCentral()
    maven("https://maven.blamejared.com") { name = "BlameJared" }
    maven("https://maven.squiddev.cc") {
        name = "SquidDev"
        content { includeGroup("cc.tweaked") }
    }
    maven("https://maven.createmod.net") {
        name = "CreateMod"
        content { includeGroup("dev.engine-room.flywheel") }
    }
    exclusiveContent {
        forRepository { maven("https://cursemaven.com") { name = "CurseMaven" } }
        filter { includeGroup("curse.maven") }
    }
    exclusiveContent {
        forRepository { maven("https://api.modrinth.com/maven") { name = "Modrinth" } }
        filter { includeGroup("maven.modrinth") }
    }
    // KubeJS and Rhino (the optional `kubejs` peer, dev runs only with -Pkubejs.run=true; see deps.kubejs).
    exclusiveContent {
        forRepository { maven("https://maven.latvian.dev/releases") { name = "LatvianDev" } }
        filter { includeGroup("dev.latvian.mods") }
    }
    // REI and its Cloth Config / Architectury dependencies (the optional `rei` peer, see deps.rei).
    exclusiveContent {
        forRepository { maven("https://maven.shedaniel.me") { name = "Shedaniel" } }
        filter {
            includeGroup("me.shedaniel")
            includeGroup("me.shedaniel.cloth")
            includeGroup("dev.architectury")
        }
    }
}

dependencies {
    modImplementation("dev.golem:golemcore-forge-$mcVersion:${prop("deps.golemcore")}+$mcVersion")
    compileOnly("org.spongepowered:mixin:0.8.5")
    annotationProcessor("org.spongepowered:mixin:0.8.5:processor")
    // Forge 1.20.1 does not bundle MixinExtras; Golem Core nests mixinextras-forge (Jar-in-Jar) and its dev runtime
    // carries it here, so HBM can compile against it without shipping a copy.
    compileOnly("io.github.llamalad7:mixinextras-common:0.3.5")
    annotationProcessor("io.github.llamalad7:mixinextras-common:0.3.5")

    val jei = propOrNull("deps.jei_mc")
    val jeiVer = propOrNull("deps.jei")
    if (jei != null && jeiVer != null) {
        modCompileOnly("mezz.jei:jei-$jei-common-api:$jeiVer")
        modCompileOnly("mezz.jei:jei-$jei-forge-api:$jeiVer")
        if (propOrNull("jei.run") != "false") modRuntimeOnly("mezz.jei:jei-$jei-forge:$jeiVer")
    }

    // EMI is an optional peer like REI, fed by the thin plugin in com.hbm.handler.emi (`-Pemi.run=true` for dev runs).
    propOrNull("deps.emi")?.let { emi ->
        modCompileOnly("maven.modrinth:emi:$emi")
        if (propOrNull("emi.run") == "true") modRuntimeOnly("maven.modrinth:emi:$emi")
    }

    // REI (Roughly Enough Items) is an optional peer like JEI: HBM's recipe-viewer declarations
    // (com.hbm.handler.jei.HbmRecipeViewer) feed it through Golem Core's dev.golem.core.rei, from the thin plugins in
    // com.hbm.handler.rei (guarded by the `rei` constant). Compiled against on every node, never shipped or required.
    // `-Prei.run=true` puts REI (with Cloth Config and Architectury) in the client run, beside JEI; off by default so
    // the recipe baselines stay REI-free. The REI Plugin Compatibilities annotation lets HBM's JEI plugin opt out of
    // that mod's JEI-on-REI layer (Forge 1.20.1 only; it exists for no later target).
    propOrNull("deps.rei")?.let { rei ->
        modCompileOnly("me.shedaniel:RoughlyEnoughItems-api-forge:$rei")
        // MDG Legacy remaps the API jar alone, not its POM dependencies; REI's API types name Cloth Config's and
        // Architectury's (Point, Rectangle, FluidStack), so they are compiled against as well.
        (findProperty("deps.rei_cloth") as String?)?.takeIf { it.isNotBlank() }?.let { modCompileOnly("me.shedaniel.cloth:cloth-config-forge:$it") }
        (findProperty("deps.rei_architectury") as String?)?.takeIf { it.isNotBlank() }?.let { modCompileOnly("dev.architectury:architectury-forge:$it") }
        compileOnly("me.shedaniel:REIPluginCompatibilities-forge-annotations:12.0.93")
        if (propOrNull("rei.run") == "true") {
            modRuntimeOnly("me.shedaniel:RoughlyEnoughItems-forge:$rei")
            // MDG Legacy's mod configurations are not transitive: REI's own dependencies are named here.
            propOrNull("deps.rei_cloth")?.let { modRuntimeOnly("me.shedaniel.cloth:cloth-config-forge:$it") }
            propOrNull("deps.rei_architectury")?.let { modRuntimeOnly("dev.architectury:architectury-forge:$it") }
        }
    }

    // GemRender (with Flywheel nested) instances gem-declared machines through Golem Core; every machine keeps its
    // vanilla BER. `-Pgemrender.run=false` launches without it, as a player without GemRender would.
    if (propOrNull("gemrender.run") != "false") {
        if (localGemRender != null) modRuntimeOnly(localGemRender)
        else propOrNull("deps.gemrender")?.let { modRuntimeOnly("curse.maven:gemrender-1735539:$it") }
    }

    // Embeddium is the Forge port of Sodium — Sodium itself ships no Forge build, so this is the
    // equivalent dev renderer for this node. Client-side only, dev runtime only, never published.
    // Jade, dev runs only (`-Pjade.run=true`): HBM's overlay declarations (com.hbm.compat.HbmBlockInfo) reach it
    // through Golem Core's dev.golem.core.jade, so HBM has no Jade dependency.
    if (propOrNull("jade.run") == "true") propOrNull("deps.jade")?.let { modRuntimeOnly("maven.modrinth:jade:$it") }
    // Just Enough Characters, dev runs only (`-Pjecharacters.run=true`): pinyin matching in HBM's search bars (Core TextSearch).
    if (propOrNull("jecharacters.run") == "true") propOrNull("deps.jecharacters")?.let { modRuntimeOnly("maven.modrinth:justenoughcharacters:$it") }
    // Applied Energistics 2 and its required GuideME, dev runs only (`-Pae2.run=true`), through Golem Core's
    // dev.golem.core.autocraft; HBM has no AE2 dependency.
    if (propOrNull("ae2.run") == "true") {
        propOrNull("deps.ae2")?.let { modRuntimeOnly("maven.modrinth:ae2:$it") { isTransitive = false } }
        propOrNull("deps.ae2_guideme")?.let { modRuntimeOnly("maven.modrinth:guideme:$it") { isTransitive = false } }
    }
    // Refined Storage 1.12, dev runs only (`-Prefinedstorage.run=true`), through Golem Core's item capability.
    if (propOrNull("refinedstorage.run") == "true") {
        propOrNull("deps.refinedstorage")?.let { modRuntimeOnly("maven.modrinth:refined-storage:$it") { isTransitive = false } }
    }
    // Mo' Bends, client dev runs only (`-Pmobends.run=true`), with the Architectury API it requires. HBM's armour follows
    // its bent skeleton through Golem Core (dev.golem.core.render.BodyAnimations); nothing here compiles against it.
    if (propOrNull("mobends.run") == "true") {
        propOrNull("deps.mobends_run")?.let { modRuntimeOnly("maven.modrinth:mo-bends-unofficial-modern-port:$it") { isTransitive = false } }
        propOrNull("deps.mobends_architectury")?.let { modRuntimeOnly("dev.architectury:architectury-forge:$it") { isTransitive = false } }
    }
    propOrNull("deps.embeddium")?.let { modRuntimeOnly("maven.modrinth:embeddium:$it") }
    // Iris (Oculus on Forge 1.20.1) for testing under shader packs: `-Pshaders.run=true` puts it in the client run.
    // Client-side, dev runtime only, never compiled against or published; off by default so the standard runs
    // and baselines keep vanilla's pipeline. Place a pack in the run's shaderpacks folder and select it in game.
    if (propOrNull("shaders.run") == "true") propOrNull("deps.oculus")?.let { modRuntimeOnly("maven.modrinth:oculus:$it") }
    // Colorwheel (or `-Pshaders.flywheel=irisflw`, `none`) draws GemRender's instances through the pack's programs.
    // `-Pcolorwheel.jar=<path>` takes a local build, `{loader}` standing for the loader; on 26.1 only with a local
    // GemRender (`gemrender.dir`), as released GemRender's own Flywheel fork lacks classes Colorwheel needs.
    if (propOrNull("shaders.run") == "true" && propOrNull("gemrender.run") != "false") {
        val flywheelCompat = propOrNull("shaders.flywheel") ?: "colorwheel"
        require(flywheelCompat in setOf("colorwheel", "irisflw", "none")) { "shaders.flywheel: colorwheel, irisflw or none" }
        val colorwheelJar = propOrNull("colorwheel.jar")?.replace("{loader}", "forge")
        if (flywheelCompat == "colorwheel" && colorwheelJar != null) {
            if (localGemRender != null || !mcVersion.startsWith("26.")) modRuntimeOnly(files(colorwheelJar))
        } else if (flywheelCompat != "none") propOrNull("deps.$flywheelCompat")?.let {
            modRuntimeOnly("maven.modrinth:${if (flywheelCompat == "irisflw") "iris-flw-compat" else "colorwheel"}:$it")
        }
    }

    // Pipez: the real third-party energy peer the foreign-bridge gametests run against. `modRuntimeOnly`
    // so the production jar is remapped for this node's dev mappings; nothing compiles against it.
    propOrNull("deps.pipez")?.let { modRuntimeOnly("maven.modrinth:pipez:$it") }

    // KubeJS is an optional peer served entirely by Golem Core's dev.golem.core.kubejs adapter (HBM has no KubeJS code).
    // Never compiled against, shipped or required. `-Pkubejs.run=true` puts KubeJS 6, Rhino and Architectury in the dev
    // runs (SRG jars, remapped by `modRuntimeOnly`) and copies harness/kubejs into each run's kubejs folder; off by
    // default so the baselines stay KubeJS-free. With -Prei.run too, Gradle keeps the newer of the two Architectury pins.
    propOrNull("deps.kubejs")?.let { kubejs ->
        if (propOrNull("kubejs.run") == "true") {
            for (mod in listOfNotNull(
                "dev.latvian.mods:kubejs-forge:$kubejs",
                "dev.latvian.mods:rhino-forge:${prop("deps.kubejs_rhino")}",
                propOrNull("deps.kubejs_architectury")?.let { "dev.architectury:architectury-forge:$it" },
            )) modRuntimeOnly(mod) { isTransitive = false }
        }
    }

    // CC: Tweaked is an optional peer: HBM's 1.7 OpenComputers components are served to it as peripherals
    // (com.hbm.compat.computer, through Golem Core's dev.golem.core.computer). Compiled against on every node,
    // never shipped or required. `-Pcomputercraft.run=true` puts the mod in the dev runs as well; it is off by
    // default so the recipe baselines stay CC-free.
    val ccMc = propOrNull("deps.cc_mc")
    val ccVer = propOrNull("deps.cc")
    if (ccMc != null && ccVer != null) {
        // HBM's peripherals need the peripheral API alone (core-api, no Minecraft types); registration is Core's.
        compileOnly("cc.tweaked:cc-tweaked-$ccMc-core-api:$ccVer") { isTransitive = false }
        if (propOrNull("computercraft.run") == "true") {
            modRuntimeOnly("cc.tweaked:cc-tweaked-$ccMc-forge:$ccVer") { isTransitive = false }
        }
    }
}

mixin {
    add(sourceSets["main"], "$modId.refmap.json")
    config("$modId.mixins.json")
}

tasks.processResources {
    val props = mapOf(
        "mod_id" to modId,
        "mod_name" to prop("mod.name"),
        "mod_version" to prop("mod.version"),
        "mod_author" to prop("mod.author"),
        "mod_license" to prop("mod.license"),
        "mod_credits" to prop("mod.credits"),
        "mod_description" to prop("mod.description"),
        "minecraft_range" to prop("deps.minecraft_range"),
        "golemcore_version" to prop("deps.golemcore"),
        "forge_loader_range" to prop("deps.forge_loader_range"),
        "java_version" to javaVersion.toString(),
        "mixin_compatibility" to if (javaVersion <= 17) "JAVA_17" else "JAVA_21",
        "modern_mixins" to "",
        "pack_format" to prop("pack_format"),
        "pack_format_entry" to "\"pack_format\": ${prop("pack_format")}",
    )
    inputs.properties(props)
    filesMatching(listOf("META-INF/mods.toml", "pack.mcmeta", "*.mixins.json")) { expand(props) }
    exclude(
        "fabric.mod.json", "$modId.fabric.mixins.json", "META-INF/neoforge.mods.toml",
        "data/$modId/neoforge/**", "data/neoforge/**",
    )
}

tasks.jar {
    manifest.attributes["MixinConfigs"] = "$modId.mixins.json"
    from(files(rootProject.file("LICENSE"), rootProject.file("LICENSE.LESSER"), rootProject.file("CREDITS.txt"))) { rename { "${it}_${prop("mod.id")}" } }
}

tasks.compileJava {
    dependsOn(tasks.named("stonecutterGenerate"))
    options.release = javaVersion
    options.isFork = true
    // 1.20.1 Forge runs javac out of memory inside the Gradle daemon's heap.
    options.forkOptions.memoryMaximumSize = "6g"
    options.compilerArgs.addAll(listOf("-Xmaxerrs", "2000"))
}
tasks.processResources { dependsOn(tasks.named("stonecutterGenerate")) }

extra["mc_version"] = mcVersion
extra["java_version"] = javaVersion.toString()
// Forge 1.20.1's community tag namespace is `forge:`, not the `c:` this mod's data is authored in —
// `c:` only became universal with NeoForge 1.21. The legacy resource pass republishes the convention
// tags under this namespace and repoints recipes at them; see ../Golem-Core/gradle/mod/legacy-recipes.gradle.kts.
// Forge nodes at 1.21+ (should any be added) would drop this line rather than change it.
extra["convention_namespace"] = "forge"
// Golem Core's shared build layer; HBM's parameters for it (golem.build.*) are in gradle.properties.
apply(from = rootProject.file("../Golem-Core/gradle/mod/run-toolchain.gradle.kts"))
// Visual test harness launch capture (shared by every Golem Core mod); see harness.json and ../Golem-Core/harness/README.md.
apply(from = rootProject.file("../Golem-Core/gradle/mod/harness-spec.gradle.kts"))
apply(from = rootProject.file("../Golem-Core/gradle/mod/legacy-recipes.gradle.kts"))
extra["loader"] = "forge"
// Orders the mod before KubeJS (optional dependency) so its script groups and bindings reach the startup scripts.
apply(from = rootProject.file("../Golem-Core/gradle/mod/kubejs-order.gradle.kts"))
// Neutral "golem:conditions" in data JSON, rewritten to this loader's spelling; see the script.
apply(from = rootProject.file("../Golem-Core/gradle/mod/recipe-conditions.gradle.kts"))
apply(from = rootProject.file("../Golem-Core/gradle/mod/legacy-biomes.gradle.kts"))
apply(from = rootProject.file("../Golem-Core/gradle/mod/legacy-assets.gradle.kts"))
// HBM's own item-model resource checks; after legacy-assets, whose parentModelOf export they read.
apply(from = rootProject.file("gradle/asset-checks.gradle.kts"))
apply(from = rootProject.file("../Golem-Core/gradle/mod/dejson.gradle.kts"))
// HBM's machine recipe tables, generated from src/recipes on 26.1 NeoForge (build.neoforge.gradle.kts); see the script.
apply(from = rootProject.file("../Golem-Core/gradle/mod/generated-data.gradle.kts"))
apply(from = rootProject.file("../Golem-Core/gradle/mod/mixin-validation.gradle.kts"))
// World importers (src/portimport and the source roots that plug into it), per node feature flags; see the script.
apply(from = rootProject.file("gradle/port-import.gradle.kts"))

// The uploaded jar: no GameTests or harness queries (see the script).
apply(from = rootProject.file("../Golem-Core/gradle/mod/release-jar.gradle.kts"))
// Credits and links in the loader metadata, from the mod.* properties.
apply(from = rootProject.file("../Golem-Core/gradle/mod/mod-metadata.gradle.kts"))
// Modrinth + CurseForge upload of this node's jar; run every node with the root `publishAllMods`.
apply(from = rootProject.file("../Golem-Core/gradle/mod/publish.gradle.kts"))

dependencies { compileOnly("org.jspecify:jspecify:1.0.0") }

// The id constants recipe declarations are written against. Generated from the live registry by
// `runGenerateIds` and committed, because the plain-JVM build step the declarations run in cannot
// load half the registry classes; see com.hbm.lib.IdConstants.
sourceSets["main"].java.srcDir(rootProject.file("src/generated/java"))

// KubeJS dev scripts (`-Pkubejs.run=true`): harness/kubejs (startup_scripts, server_scripts, client_scripts) is copied
// into each run's kubejs folder (runs/harness too: the harness clients' game folder). A copy, not a sync: KubeJS writes its own config and exports beside the scripts.
if (propOrNull("kubejs.run") == "true" && propOrNull("deps.kubejs") != null) {
    for ((run, tasksOfRun) in listOf("client" to listOf("runClient", "prepareClientRun"), "harness" to listOf("runClient", "prepareClientRun"), "server" to listOf("runServer", "prepareServerRun"), "gametest" to listOf("runGameTestServer", "prepareGameTestServerRun"))) {
        val copy = tasks.register<Copy>("copyKubeJsScripts${run.replaceFirstChar { it.uppercase() }}") {
            description = "Copies harness/kubejs into the $run run's kubejs folder (-Pkubejs.run)."
            from(rootProject.file("harness/kubejs")) { exclude("README.md") }
            into(layout.projectDirectory.dir("runs/$run/kubejs"))
        }
        tasks.matching { it.name in tasksOfRun }.configureEach { dependsOn(copy) }
    }
}
