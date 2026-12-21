import groovy.json.JsonSlurper

plugins {
    /*
      Loom ships as two plugins from 1.17.20. `-remap` is the classic one that maps
      the game jar into readable names; the plain one skips that stage entirely and
      is the only one that will configure without a `mappings` dependency. Which of
      them a target needs depends on whether its Minecraft version is obfuscated, so
      both are put on the classpath here and exactly one is applied below.
    */
    id("net.fabricmc.fabric-loom-remap") version "1.17.20" apply false
    id("net.fabricmc.fabric-loom") version "1.17.20" apply false
    kotlin("jvm") version "2.3.21"
}

/*
  Supplied per target by Stonecutter from versions/<mc>/gradle.properties. Read before
  `version` because the Minecraft version goes into the artifact name: every target
  writes to its own versions/<mc>/build/libs, but the jars all came out on the same
  file name, so the launcher had no way to tell a 1.21.4 build from a 1.21.11 one. The
  Fabric-style `+<mc>` suffix is exactly what it parses to pick the right jar.
*/
val minecraftVersion = property("minecraft_version") as String

/*
  1.21.11 was the last obfuscated release. From 26.1 the game ships unobfuscated and
  with parameter names, so Mojang publishes no client_mappings for it and Fabric has
  retired Yarn - there is nothing to remap against and nothing that needs remapping.
  Those releases also require Java 25; everything before them builds on 21.
*/
val unobfuscated = !minecraftVersion.startsWith("1.")
val javaVersion = if (unobfuscated) 25 else 21

apply(plugin = if (unobfuscated) "net.fabricmc.fabric-loom" else "net.fabricmc.fabric-loom-remap")

// Applying by id rather than in the plugins block means no generated `loom { }`
// accessor, so the extension is looked up by type instead.
val loom = extensions.getByType<net.fabricmc.loom.api.LoomGradleExtensionAPI>()

// The launcher, Windows package and every Minecraft target share one release version.
val launcherPackage = JsonSlurper().parseText(
    providers.fileContents(rootProject.layout.projectDirectory.file("launcher/package.json")).asText.get()
) as Map<*, *>
val riverVersion = launcherPackage["riverVersion"] as? String
    ?: error("launcher/package.json must define riverVersion")
require(Regex("""(0|[1-9]\d*)(\.(0|[1-9]\d*)){2,3}""").matches(riverVersion)) {
    "riverVersion must be canonical MAJOR.MINOR.PATCH[.HOTFIX]"
}
version = "$riverVersion+$minecraftVersion"
group = "dev.wyz"

base {
    archivesName.set("clientcore")
}

repositories {
    maven("https://jitpack.io")
    maven("https://api.modrinth.com/maven")
}

// Supplied per version by Stonecutter from versions/<ver>/gradle.properties, so
// this file is built once per entry in settings.gradle.kts rather than copied.
val fabricLoaderVersion = property("fabric_loader") as String
val fabricApiVersion = property("fabric_api") as String
val fabricKotlinVersion = property("fabric_kotlin") as String
val packFormat = property("pack_format") as String

/*
  From pack format 65 the game refuses a pack that declares only `pack_format`:
  "Pack declares support for version newer than 64, but is missing mandatory fields
  min_format and max_format". River was declaring just the one field on every target,
  so on 1.21.11 and both 26.x builds its own assets were being rejected outright.
  Each target builds for exactly one game version, so the range is that version alone.
*/
val packFormatRange = if (packFormat.toInt() > 64) {
    """,
    "min_format": $packFormat,
    "max_format": $packFormat"""
} else {
    ""
}

loom.splitEnvironmentSourceSets()

// Development only. When RIVER_DEV_ACCESS_TOKEN is set in the environment (by a local helper that reads the
// launcher's own sign-in; nothing stores it), runClient signs in as that account, like the launcher does,
// so friends, Music Jam and anything else that needs a real Minecraft session work in the dev client.
// With the variables unset this does nothing.
System.getenv("RIVER_DEV_ACCESS_TOKEN")?.takeIf { it.isNotBlank() }?.let { devToken ->
    val devName = System.getenv("RIVER_DEV_USERNAME").orEmpty()
    val devUuid = System.getenv("RIVER_DEV_UUID").orEmpty()
    if (devName.isNotBlank() && devUuid.isNotBlank()) {
        loom.runs.configureEach {
            if (name == "client") {
                programArgs("--username", devName, "--uuid", devUuid, "--accessToken", devToken, "--userType", "msa")
            }
        }
    }
}

// Development only, for screenshots and videos: RIVER_DEV_FAKE_NAME gives the offline dev client a made-up
// player name instead of PlayerNNN. Does nothing when a real dev sign-in above is used.
if (System.getenv("RIVER_DEV_ACCESS_TOKEN").isNullOrBlank()) {
    System.getenv("RIVER_DEV_FAKE_NAME")?.takeIf { it.matches(Regex("[A-Za-z0-9_]{3,16}")) }?.let { fake ->
        loom.runs.configureEach {
            if (name == "client") programArgs("--username", fake)
        }
    }
}

loom.mods.create("clientcore") {
    sourceSet(sourceSets["main"])
    sourceSet(sourceSets["client"])
}

/*
  The `mod*` configurations exist to run a dependency through remapping on the way in.
  The no-remap plugin has no such stage and so does not declare them: on those targets
  a mod jar is already in the names the game uses and goes on the plain configuration.
*/
val modImplementation = if (unobfuscated) "implementation" else "modImplementation"
val modRuntimeOnly = if (unobfuscated) "runtimeOnly" else "modRuntimeOnly"

dependencies {
    "minecraft"("com.mojang:minecraft:$minecraftVersion")
    if (!unobfuscated) {
        "mappings"(loom.officialMojangMappings())
    }

    modImplementation("net.fabricmc:fabric-loader:$fabricLoaderVersion")
    modImplementation("net.fabricmc.fabric-api:fabric-api:$fabricApiVersion")
    modImplementation("net.fabricmc:fabric-language-kotlin:$fabricKotlinVersion")

    testImplementation("org.junit.jupiter:junit-jupiter:6.0.3")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:6.0.3")

    /*
      Dev-run parity with the launcher's optimization suite: the real client always
      ships with these (ensureOptimizationSuite in the launcher installs them from
      Modrinth), so runClient loads the same core set - otherwise dev-instance FPS
      comparisons are meaningless. Runtime-only: never compiled against, not bundled.

      Pinned to the development version, and only added there. The other targets are
      build-only, and handing a 1.21.11 mod jar to a 26.x target would ask Loom to
      remap a jar built for a different game.
    */
    if (minecraftVersion == "1.21.11") {
        modRuntimeOnly("maven.modrinth:sodium:mc1.21.11-0.8.13-fabric")
        modRuntimeOnly("maven.modrinth:lithium:mc1.21.11-0.21.4-fabric")
        modRuntimeOnly("maven.modrinth:ferrite-core:8.2.0-fabric")
        modRuntimeOnly("maven.modrinth:immediatelyfast:1.14.3+1.21.11-fabric")
    }
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(javaVersion))
    }

    withSourcesJar()
}

kotlin {
    jvmToolchain(javaVersion)
}

/*
  Global Phone (beta): texts and calls with River friends, in every target's jar while
  river.phone is true. It carries WebRTC and its native libraries (dev.globalphone packages).
*/
val phoneBundle: Configuration by configurations.creating
// Only the versions the phone has been ported to; add one here once it compiles and boots.
val withPhone = minecraftVersion in setOf("1.21.10", "1.21.11", "26.1.2", "26.2", "26.3") &&
    providers.gradleProperty("river.phone").orNull == "true"
if (withPhone) {
    dependencies {
        val webrtc = "dev.onvoid.webrtc:webrtc-java:1.0.2"
        "clientImplementation"(webrtc)
        phoneBundle(webrtc)
        listOf("windows-x86_64", "linux-x86_64", "macos-x86_64", "macos-aarch64").forEach {
            "clientRuntimeOnly"("$webrtc:$it")
            phoneBundle("$webrtc:$it")
        }
    }
    tasks.named<org.gradle.jvm.tasks.Jar>("jar") {
        from(rootProject.file("phone/LICENSE")) { rename { "LICENSE_global-phone" } }
        from({ phoneBundle.map { zipTree(it) } }) {
            exclude("META-INF/MANIFEST.MF", "META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA", "META-INF/versions/**", "module-info.class")
            eachFile { if (path.startsWith("META-INF/")) path = "META-INF/licenses/webrtc-java/" + path.removePrefix("META-INF/") }
            includeEmptyDirs = false
        }
    }
}

tasks.test {
    useJUnitPlatform()
}

tasks.processResources {
    inputs.property("version", project.version)
    inputs.property("minecraft_version", minecraftVersion)
    inputs.property("fabric_loader", fabricLoaderVersion)
    inputs.property("pack_format", packFormat)
    inputs.property("java_version", javaVersion)
    inputs.property("with_phone", withPhone)

    // The mod metadata and the pack format are the only resources that differ
    // per version, so they are templated rather than duplicated per tree.
    // The Java requirement is declared rather than fixed at 21: the 26.x builds are
    // compiled to 25 and would fail with a class-version error on 21, so Fabric should
    // say so plainly instead of letting the load crash.
    // Added here rather than templated, so the file stays valid JSON for Loom to read.
    if (withPhone) {
        filesMatching("fabric.mod.json") {
            filter { it.replace("\"clientcore.mixins.json\"", "\"clientcore.mixins.json\", \"globalphone.mixins.json\"") }
        }
    }
    filesMatching(listOf("fabric.mod.json", "pack.mcmeta")) {
        expand(
            "version" to project.version,
            "minecraft_version" to minecraftVersion,
            "fabric_loader" to fabricLoaderVersion,
            "pack_format" to packFormat,
            "pack_format_range" to packFormatRange,
            "java_version" to javaVersion
        )
    }
}

// pack.mcmeta lives in the client source set, which gets its own task under
// splitEnvironmentSourceSets(), so templating it needs configuring separately.
tasks.named<ProcessResources>("processClientResources") {
    inputs.property("minecraft_version", minecraftVersion)
    inputs.property("pack_format", packFormat)
    inputs.property("pack_format_range", packFormatRange)
    // These post effects use uniform blocks introduced in 1.21.6. Older clients
    // use the lyric halo fallback and do not offer the saturation setting.
    if (minecraftVersion in setOf("1.21", "1.21.1", "1.21.2", "1.21.3", "1.21.4", "1.21.5")) {
        exclude("assets/clientcore/post_effect/**")
    }
    // The full-screen vertex shader moved from post/ to core/ in 1.21.9.
    if (minecraftVersion in setOf("1.21.6", "1.21.7", "1.21.8")) {
        filesMatching("assets/clientcore/post_effect/*.json") {
            filter { line -> line.replace("minecraft:core/screenquad", "minecraft:post/screenquad") }
        }
    }
    filesMatching("pack.mcmeta") {
        expand("pack_format" to packFormat, "pack_format_range" to packFormatRange)
    }
    /*
      26.3 compiles shaders to SPIR-V, which wants a location on every input and output and the
      extension that allows it. Older versions keep the plain shaders, so a driver without that
      extension is not affected. River declares a shader's values in the same order on both
      stages, so numbering them in order lines them up, and the vertex inputs follow the format.
      26.3 also moved TextureMat up to second place in DynamicTransforms. River's shaders keep the
      old order, and reading it unchanged makes ColorModulator's alpha 0, so everything drawn
      through them is invisible.
    */
    val shaderMinor = minecraftVersion.split('.').let { if (it[0] == "26") it.getOrNull(1)?.toIntOrNull() ?: 0 else -1 }
    if (shaderMinor >= 3) {
        filesMatching(listOf("**/*.vsh", "**/*.fsh")) {
            var nextIn = 0
            var nextOut = 0
            val io = Regex("""^(\s*)((?:flat\s+)?)(in|out)(\s+\w+\s+\w+\s*;.*)$""")
            filter { line ->
                val match = io.find(line)
                when {
                    line.startsWith("#version") -> line + "\n#extension GL_ARB_separate_shader_objects : require"
                    line.trim() == "mat4 ModelViewMat;" -> line + "\n" + line.replace("ModelViewMat", "TextureMat")
                    line.trim() == "mat4 TextureMat;" -> ""
                    match != null -> {
                        val (indent, flat, direction, rest) = match.destructured
                        val location = if (direction == "in") nextIn++ else nextOut++
                        "${indent}layout(location = $location) $flat$direction$rest"
                    }
                    else -> line
                }
            }
        }
    }
}

// Client + main source sets can contribute the same resource path.
tasks.withType<org.gradle.jvm.tasks.Jar>().configureEach {
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(javaVersion)
}

/*
  The phone is written against 1.21.11 names. Where a release only renamed something, its copy of
  the phone's sources is rewritten here instead of carrying a //? block at every use.
*/
if (withPhone && minecraftVersion != "1.21.11") {
    val renames = if (minecraftVersion.startsWith("1.")) listOf(
        Regex("""\bnet\.minecraft\.resources\.Identifier\b""") to "net.minecraft.resources.ResourceLocation",
        Regex("""\bIdentifier\b""") to "ResourceLocation",
        Regex("""\.identifier\(\)""") to ".location()",
        Regex("""client\.model\.player\.PlayerModel""") to "client.model.PlayerModel",
        Regex("""client\.renderer\.rendertype\.RenderTypes""") to "client.renderer.RenderType",
        Regex("""\bRenderTypes\b""") to "RenderType",
        Regex("""net\.minecraft\.util\.Util\b""") to "net.minecraft.Util"
    ) else listOf(
        Regex("""\bGuiGraphics\b""") to "GuiGraphicsExtractor",
        Regex("""\bPlayerFaceRenderer\.draw\b""") to "PlayerFaceExtractor.extractRenderState",
        Regex("""\bPlayerFaceRenderer\b""") to "PlayerFaceExtractor",
        Regex("""client\.gui\.render\.state\.GuiRenderState""") to "client.renderer.state.gui.GuiRenderState",
        Regex("""keybinding\.v1\.KeyBindingHelper""") to "keymapping.v1.KeyMappingHelper",
        Regex("""KeyBindingHelper\.registerKeyBinding""") to "KeyMappingHelper.registerKeyMapping",
        Regex("""LivingEntityFeatureRendererRegistrationCallback""") to "LivingEntityRenderLayerRegistrationCallback",
        Regex("""rendering\.v1\.world\.WorldRenderEvents""") to "rendering.v1.level.LevelRenderEvents",
        Regex("""\bWorldRenderEvents\b""") to "LevelRenderEvents",
        Regex("""public void renderBackground\(""") to "public void extractBackground(",
        Regex("""public void render\((?=GuiGraphicsExtractor ctx, int mouseX)""") to "public void extractRenderState(",
        Regex("""super\.render\((?=ctx, mouseX)""") to "super.extractRenderState(",
        Regex("""ctx\.drawString\(""") to "ctx.text(",
        Regex("""\brenderEntityInInventoryFollowsMouse\b""") to "extractEntityInInventoryFollowsMouse",
        Regex("""os\.chr\(c, input\.modifiers\(\)\)""") to "os.chr(c, 0)"
    )
    // 26.2 moved the open screen onto Gui and the main render target onto GameRenderer.
    val screenRenames = if (minecraftVersion in setOf("26.2", "26.3")) listOf(
        Regex("""\b(mc|Minecraft\.getInstance\(\))\.screen\b""") to "$1.gui.screen()",
        Regex("""\b(mc|Minecraft\.getInstance\(\))\.setScreen\(""") to "$1.gui.setScreen(",
        Regex("""(?<![;/])\bgetMainRenderTarget\(\)""") to "gameRenderer.mainRenderTarget()",
        Regex("""\bmc\.options\.hideGui\b""") to "mc.gui.hud.isHidden()"
    ) else emptyList()
    // 26.3 moved the graphics classes out of blaze3d.
    val graphicsRenames = if (minecraftVersion == "26.3") listOf(
        Regex("""com\.mojang\.blaze3d\.textures\.""") to "com.mojang.renderpearl.api.textures.",
        Regex("""com\.mojang\.blaze3d\.buffers\.""") to "com.mojang.renderpearl.api.buffers.",
        Regex("""com\.mojang\.blaze3d\.systems\.(CommandEncoder|RenderPass)\b""") to "com.mojang.renderpearl.api.commands.$1",
        Regex("""com\.mojang\.blaze3d\.GpuFormat\b""") to "com.mojang.renderpearl.api.GpuFormat",
        Regex("""com\.mojang\.authlib\.yggdrasil\.ProfileResult\b""") to "com.mojang.authlib.services.ProfileResult",
        Regex("""\bpose\.mulPose\(""") to "pose.rotate(",
        Regex("""\bType\.KEYSYM\b""") to "Type.KEYBOARD",
        Regex("""input\.scancode\(\)""") to "input.keycode()",
        // GameRenderer.render lost its parameters.
        Regex("""DeltaTracker delta, boolean tick, CallbackInfo ci""") to "CallbackInfo ci",
        Regex("""InputConstants\.isKeyDown\(Minecraft\.getInstance\(\)\.getWindow\(\), """) to "InputConstants.isKeyDown("
    ) else emptyList()
    tasks.matching { it.name.startsWith("compileClient") }.configureEach {
        doFirst {
            layout.buildDirectory.dir("generated/stonecutter/client").get().asFileTree.matching {
                include("**/dev/globalphone/**", "**/dev/wyz/clientcore/phone/**")
            }.forEach { file ->
                val text = file.readText()
                val renamed = (renames + screenRenames + graphicsRenames).fold(text) { out, (from, to) -> out.replace(from, to) }
                if (renamed != text) file.writeText(renamed)
            }
        }
    }
}
