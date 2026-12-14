/**
 * Custom DITA-OT Plugin Development Example (Kotlin DSL)
 *
 * Same workflow as examples/custom-plugin-dev (Groovy DSL), written in Kotlin:
 * 1. Download DITA-OT with the built-in DitaOtDownloadTask
 * 2. Install the custom plugin with the built-in DitaOtInstallPluginTask
 * 3. Transform the test content with the plugin (task "transform")
 * 4. Run the whole cycle with "dev"
 *
 * Usage:
 *   ./gradlew dev                    # Install plugin and run the transformation
 *   ./gradlew dev --continuous       # Auto-rebuild when files change
 *   ./gradlew installMyPlugin --info # Debug plugin installation
 *   ./gradlew clean dev              # Full clean rebuild
 */

import com.github.jyjeanne.DitaOtDownloadTask
import com.github.jyjeanne.DitaOtInstallPluginTask
import com.github.jyjeanne.DitaOtTask
import java.security.MessageDigest
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property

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

logger.lifecycle("Custom Plugin Development Configuration:")
logger.lifecycle("  DITA-OT Version: $ditaOtVersion")
logger.lifecycle("  Plugin Source: ${myPluginDir.absolutePath}")

// ============================================================================
// Custom task types: release checks, written like the built-in task types
// ============================================================================

/** Checks that plugin.xml declares the same version as the build. */
abstract class VerifyPluginVersionTask : DefaultTask() {
    @get:InputFile
    abstract val descriptor: RegularFileProperty

    @get:Input
    abstract val expectedVersion: Property<String>

    @TaskAction
    fun verify() {
        val text = descriptor.get().asFile.readText()
        val declared = Regex("<feature extension=\"package\\.version\" value=\"([^\"]+)\"")
            .find(text)?.groupValues?.get(1)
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
// Task: Install Custom Plugin (built-in)
// ============================================================================

tasks.register<VerifyPluginVersionTask>("verifyPluginVersion") {
    description = "Check that plugin.xml declares the project version"
    group = "verification"

    descriptor.set(layout.projectDirectory.file("src/my-custom-plugin/plugin.xml"))
    expectedVersion.set(project.version.toString())
}

tasks.register<ChecksumPluginTask>("checksumPlugin") {
    description = "Write the SHA-256 checksum of the plugin ZIP file"
    group = "dita"
    dependsOn("packagePlugin")

    zipFile.set(layout.buildDirectory.file("plugin/my-custom-plugin.zip"))
    checksumFile.set(layout.buildDirectory.file("plugin/my-custom-plugin.zip.sha256"))
}

tasks.named("check") { dependsOn("verifyPluginVersion") }
tasks.named("assemble") { dependsOn("packagePlugin", "checksumPlugin") }

// Package the plugin as a ZIP file, as users receive it: DITA-OT installs ZIP files.
val pluginZip = layout.buildDirectory.file("plugin/my-custom-plugin.zip")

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
// Task: List Installed Plugins
// ============================================================================

tasks.register<Exec>("listPlugins") {
    description = "List installed DITA-OT plugins"
    group = "Plugin Development"
    dependsOn("downloadDitaOt")

    workingDir(ditaOtHome.get().asFile)

    val isWindows = System.getProperty("os.name").lowercase().contains("windows")
    val ditaCmd = if (isWindows) "bin/dita.bat" else "bin/dita"

    commandLine(ditaCmd, "plugins")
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
// Default Task
// ============================================================================

defaultTasks("dev")
