/**
 * Custom DITA-OT Plugin Development Example (Kotlin DSL)
 *
 * Same workflow as examples/custom-plugin-dev (Groovy DSL), written in Kotlin.
 * Covers the whole life cycle of a DITA-OT plugin:
 * 1. Set up:    download DITA-OT with the built-in DitaOtDownloadTask
 * 2. Develop:   package the plugin, install it, transform test content (dev, --continuous)
 * 3. Test:      validate content, check links, verify the output (check)
 * 4. Release:   ZIP, SHA-256 checksum and plugin registry entry (assemble)
 * The full guide: docs/PLUGIN_LIFECYCLE.md in the dita-ot-gradle repository.
 *
 * Usage:
 *   ./gradlew dev                    # Install plugin and run the transformation
 *   ./gradlew dev --continuous       # Auto-rebuild when files change
 *   ./gradlew check                  # Version check, validation, link check, output check
 *   ./gradlew assemble               # Plugin ZIP, checksum and registry entry in build/plugin/
 *   ./gradlew installMyPlugin --info # Debug plugin installation
 *   ./gradlew clean dev              # Full clean rebuild
 */

import com.github.jyjeanne.DitaLinkCheckTask
import com.github.jyjeanne.DitaOtDownloadTask
import com.github.jyjeanne.DitaOtInstallPluginTask
import com.github.jyjeanne.DitaOtTask
import com.github.jyjeanne.DitaOtValidateTask
import groovy.json.JsonOutput
import java.security.MessageDigest
import javax.xml.parsers.DocumentBuilderFactory
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.w3c.dom.Element

plugins {
    base // provides the check and assemble lifecycle tasks
    id("io.github.jyjeanne.dita-ot-gradle") version "2.8.8"
}

// ============================================================================
// Configuration
// ============================================================================

val ditaOtVersion: String = (findProperty("ditaOtVersion") as String?) ?: "4.4.2"
// Named ditaOtHome, not ditaOtDir: inside a task block, ditaOtDir is the task's own
// property, so a script value with that name would be read back by mistake.
val ditaOtHome = layout.buildDirectory.dir("dita-ot/dita-ot-$ditaOtVersion")
val myPluginDir = file("src/my-custom-plugin")
val pluginDescriptor = layout.projectDirectory.file("src/my-custom-plugin/plugin.xml")
val pluginZip = layout.buildDirectory.file("plugin/my-custom-plugin.zip")

logger.lifecycle("Custom Plugin Development Configuration:")
logger.lifecycle("  DITA-OT Version: $ditaOtVersion")
logger.lifecycle("  Plugin Source: ${myPluginDir.absolutePath}")

// ============================================================================
// Custom task types: release checks, written like the built-in task types
// ============================================================================

/**
 * Reads the plugin id and version from a plugin.xml file.
 * The version is the <plugin version="..."> attribute, as in DITA-OT's own plugins;
 * older plugins declare it with <feature extension="package.version" value="..."/>.
 */
class PluginDescriptor(file: File) {
    val id: String
    val version: String?

    init {
        val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement
        id = root.getAttribute("id")
        val features = root.getElementsByTagName("feature")
        val legacyVersion = (0 until features.length)
            .map { features.item(it) as Element }
            .lastOrNull { it.getAttribute("extension") == "package.version" }
            ?.getAttribute("value")
        version = root.getAttribute("version").ifEmpty { legacyVersion }
    }
}

/** Checks that plugin.xml declares the same version as the build. */
abstract class VerifyPluginVersionTask : DefaultTask() {
    @get:InputFile
    abstract val descriptor: RegularFileProperty

    @get:Input
    abstract val expectedVersion: Property<String>

    @TaskAction
    fun verify() {
        val declared = PluginDescriptor(descriptor.get().asFile).version
        check(declared == expectedVersion.get()) {
            "plugin.xml declares version $declared, the build declares ${expectedVersion.get()}"
        }
        logger.lifecycle("plugin.xml declares version ${expectedVersion.get()}, as the build does")
    }
}

/** Writes the SHA-256 checksum of the plugin ZIP file. */
abstract class ChecksumPluginTask : DefaultTask() {
    @get:InputFile
    abstract val zipFile: RegularFileProperty

    @get:OutputFile
    abstract val checksumFile: RegularFileProperty

    @TaskAction
    fun checksum() {
        val bytes = MessageDigest.getInstance("SHA-256").digest(zipFile.get().asFile.readBytes())
        val hex = bytes.joinToString("") { "%02x".format(it) }
        checksumFile.get().asFile.writeText("$hex\n")
        logger.lifecycle("SHA-256: $hex")
    }
}

/**
 * Checks that the transformation applied the plugin: every listed page must exist
 * and contain every expected text (CSS link, theme class, header...).
 */
abstract class VerifyOutputTask : DefaultTask() {
    @get:InputDirectory
    abstract val outputDir: DirectoryProperty

    @get:Input
    abstract val pages: ListProperty<String>

    @get:Input
    abstract val expectedText: ListProperty<String>

    @TaskAction
    fun verify() {
        val problems = pages.get().flatMap { page ->
            val file = outputDir.file(page).get().asFile
            if (!file.isFile) {
                listOf("$page: missing")
            } else {
                val html = file.readText()
                expectedText.get().filterNot { html.contains(it) }.map { "$page: does not contain '$it'" }
            }
        }
        if (problems.isNotEmpty()) {
            throw GradleException("The output does not show the plugin's customizations:\n  " + problems.joinToString("\n  "))
        }
        logger.lifecycle("Output OK: ${pages.get().joinToString(", ")} contain ${expectedText.get()}")
    }
}

/**
 * Writes this version's entry for the DITA-OT plugin registry (https://github.com/dita-ot/registry):
 * one element of the array in <plugin-id>.json, with name, vers, deps, url and cksum.
 */
abstract class RegistryEntryTask : DefaultTask() {
    @get:InputFile
    abstract val descriptor: RegularFileProperty

    @get:InputFile
    abstract val checksumFile: RegularFileProperty

    /** Download URL of the released ZIP; "{version}" is replaced by the plugin version. */
    @get:Input
    abstract val downloadUrl: Property<String>

    /** Required DITA-OT version, as a semver range on org.dita.base, for example ">=4.4.2". */
    @get:Input
    abstract val ditaOtRequirement: Property<String>

    @get:OutputFile
    abstract val entryFile: RegularFileProperty

    @TaskAction
    fun write() {
        val plugin = PluginDescriptor(descriptor.get().asFile)
        val version = checkNotNull(plugin.version) { "plugin.xml declares no version" }
        val url = downloadUrl.get().replace("{version}", version)
        val entry = linkedMapOf(
            "name" to plugin.id,
            "vers" to version,
            "deps" to listOf(linkedMapOf("name" to "org.dita.base", "req" to ditaOtRequirement.get())),
            "url" to url,
            "cksum" to checksumFile.get().asFile.readText().trim()
        )
        entryFile.get().asFile.writeText(JsonOutput.prettyPrint(JsonOutput.toJson(entry)) + "\n")
        logger.lifecycle("Registry entry for ${plugin.id} $version: ${entryFile.get().asFile}")
        if (url.contains("OWNER/REPO")) {
            logger.warn("pluginDownloadUrl still has the OWNER/REPO placeholder: set it in gradle.properties before publishing")
        }
    }
}

/**
 * Lists the plugins installed in a DITA-OT installation, with their versions.
 * Reads plugins/<id>/plugin.xml instead of running "dita plugins", so it needs no
 * shell script and works the same on every OS.
 */
abstract class ListPluginsTask : DefaultTask() {
    @get:Internal
    abstract val ditaOtDir: DirectoryProperty

    /** plugin.xml of this project's plugin, to mark it in the list. */
    @get:Internal
    abstract val descriptor: RegularFileProperty

    @TaskAction
    fun list() {
        val thisPluginId = PluginDescriptor(descriptor.get().asFile).id
        val pluginsDir = ditaOtDir.dir("plugins").get().asFile
        val descriptors = (pluginsDir.listFiles() ?: emptyArray())
            .map { File(it, "plugin.xml") }
            .filter { it.isFile }
            .map { PluginDescriptor(it) }
            .sortedBy { it.id }
        descriptors.forEach { p ->
            val marker = if (p.id == thisPluginId) "  <-- this plugin" else ""
            logger.lifecycle("  %-45s %s%s".format(p.id, p.version ?: "-", marker))
        }
        logger.lifecycle("${descriptors.size} plugins in $pluginsDir")
    }
}

// ============================================================================
// Task: Download DITA-OT (built-in)
// ============================================================================

tasks.register<DitaOtDownloadTask>("downloadDitaOt") {
    description = "Download DITA-OT from GitHub releases"
    group = "DITA-OT Setup"

    version.set(ditaOtVersion)
    destinationDir.set(layout.buildDirectory.dir("dita-ot"))

    // Configure retries for reliability
    retries.set(3)
    connectTimeout.set(30000)
    readTimeout.set(60000)
}

// ============================================================================
// Task: Package and install the plugin (built-in install task)
// ============================================================================

// Package the plugin as a ZIP file, as users receive it: DITA-OT installs ZIP files.
tasks.register<Zip>("packagePlugin") {
    description = "Package the custom plugin as a ZIP file"
    group = "Plugin Development"

    archiveFileName.set("my-custom-plugin.zip")
    destinationDirectory.set(layout.buildDirectory.dir("plugin"))
    from(myPluginDir)
}

tasks.register<DitaOtInstallPluginTask>("installMyPlugin") {
    description = "Install custom plugin into DITA-OT"
    group = "Plugin Development"
    dependsOn("downloadDitaOt", "packagePlugin")

    ditaOtDir.set(ditaOtHome)
    plugins.set(listOf(pluginZip.get().asFile.absolutePath))

    // Force reinstall if plugin source changed
    force.set(true)
    retries.set(2)
}

// ============================================================================
// Task: Transform test content with the plugin
// ============================================================================

tasks.register<DitaOtTask>("transform") {
    description = "Transform the test content with the custom plugin"
    group = "Plugin Development"
    dependsOn("installMyPlugin")
    inputs.file(pluginZip) // re-run the transformation when the plugin changes

    ditaOt(ditaOtHome.get().asFile)
    input("test-content/test.ditamap")
    output("build/test-output")
    transtype("my-custom-html") // Your plugin's transtype

    properties {
        property("processing-mode", "strict")
        property("args.debug", "yes")
    }
}

// ============================================================================
// Task: Development Workflow
// ============================================================================

tasks.register("dev") {
    description = "Quick development cycle: install plugin and transform"
    group = "Plugin Development"
    dependsOn("transform")
}

// ============================================================================
// Tasks: Test and validate (all part of "check")
// ============================================================================

tasks.register<VerifyPluginVersionTask>("verifyPluginVersion") {
    description = "Check that plugin.xml declares the project version"
    group = "verification"

    descriptor.set(pluginDescriptor)
    expectedVersion.set(project.version.toString())
}

tasks.register<DitaOtValidateTask>("validateContent") {
    description = "Validate the test content with DITA-OT, with the plugin installed"
    group = "verification"
    dependsOn("installMyPlugin")

    ditaOtDir.set(ditaOtHome)
    input("test-content/test.ditamap")
}

tasks.register<DitaLinkCheckTask>("checkLinks") {
    description = "Check the links in the test content"
    group = "verification"

    input("test-content/test.ditamap")
}

tasks.register<VerifyOutputTask>("verifyOutput") {
    description = "Check that the output uses the plugin CSS, theme class and header"
    group = "verification"
    dependsOn("transform")

    outputDir.set(layout.buildDirectory.dir("test-output"))
    // Topic pages: the running header (args.hdr) is not added to the index (TOC) page
    pages.set(listOf("topics/overview.html", "topics/features.html", "topics/usage.html"))
    expectedText.set(listOf("css/custom-style.css", "my-custom-theme", "custom-header"))
}

// ============================================================================
// Tasks: Release files (all part of "assemble")
// ============================================================================

val checksumPlugin = tasks.register<ChecksumPluginTask>("checksumPlugin") {
    description = "Write the SHA-256 checksum of the plugin ZIP file"
    group = "dita"
    dependsOn("packagePlugin")

    zipFile.set(pluginZip)
    checksumFile.set(layout.buildDirectory.file("plugin/my-custom-plugin.zip.sha256"))
}

tasks.register<RegistryEntryTask>("registryEntry") {
    description = "Write the DITA-OT plugin registry entry for this version"
    group = "dita"
    dependsOn(checksumPlugin)

    descriptor.set(pluginDescriptor)
    checksumFile.set(checksumPlugin.flatMap { it.checksumFile })
    downloadUrl.set(providers.gradleProperty("pluginDownloadUrl"))
    ditaOtRequirement.set(providers.gradleProperty("ditaOtRequirement"))
    entryFile.set(layout.buildDirectory.file("plugin/registry-entry.json"))
}

// ============================================================================
// Task: List Installed Plugins
// ============================================================================

tasks.register<ListPluginsTask>("listPlugins") {
    description = "List installed DITA-OT plugins and their versions"
    group = "Plugin Development"
    dependsOn("downloadDitaOt")
    mustRunAfter("installMyPlugin") // in the same build, show the plugin just installed

    ditaOtDir.set(ditaOtHome)
    descriptor.set(pluginDescriptor)
}

// ============================================================================
// Task: Clean All
// ============================================================================

tasks.register<Delete>("cleanAll") {
    description = "Clean all build outputs including downloaded DITA-OT"
    group = "Plugin Development"

    delete(layout.buildDirectory)
}

// ============================================================================
// Lifecycle and Default Task
// ============================================================================

tasks.named("check") { dependsOn("verifyPluginVersion", "validateContent", "checkLinks", "verifyOutput") }
tasks.named("assemble") { dependsOn("packagePlugin", "checksumPlugin", "registryEntry") }

defaultTasks("dev")
