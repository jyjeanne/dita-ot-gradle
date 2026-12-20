# DITA-OT Plugin Life Cycle with Gradle

This guide covers every step of a DITA Open Toolkit (DITA-OT) plugin's life: setting up DITA-OT, developing the plugin, testing it, building the release files, publishing them, and maintaining the plugin afterwards. It applies to a new plugin and to an existing one you take over.

It is based on the two plugin templates in this repository. They have the same tasks, the same plugin and the same behavior; only the build script language differs:

| Template | Build script |
|----------|--------------|
| [`examples/custom-plugin-dev`](../examples/custom-plugin-dev) | Groovy DSL (`build.gradle`) |
| [`examples/custom-plugin-dev-kotlin`](../examples/custom-plugin-dev-kotlin) | Kotlin DSL (`build.gradle.kts`) |

Everything up to the release files is automated by Gradle tasks. Publishing (a GitHub release and a pull request to the DITA-OT plugin registry) is a manual step, described in [Stage 5](#stage-5-publish).

## The life cycle at a glance

```mermaid
flowchart LR
    S1["1. Set up<br/>downloadDitaOt"] --> S2["2. Develop<br/>dev / dev --continuous"]
    S2 --> S3["3. Test and validate<br/>check"]
    S3 -- "a check fails" --> S2
    S3 --> S4["4. Release files<br/>assemble"]
    S4 --> S5["5. Publish<br/>GitHub release + registry PR"]
    S5 --> S6["6. Maintain<br/>new DITA-OT, fixes"]
    S6 --> S2
```

| Stage | Command | Result |
|-------|---------|--------|
| 1. Set up | `./gradlew downloadDitaOt` | DITA-OT in `build/dita-ot/dita-ot-<version>/` |
| 2. Develop | `./gradlew dev` (or `dev --continuous`) | Plugin installed in that DITA-OT, test output in `build/test-output/` |
| 3. Test and validate | `./gradlew check` | Version, links, content and output checked; the build fails on any problem |
| 4. Release files | `./gradlew check assemble` | `build/plugin/my-custom-plugin.zip`, `.zip.sha256`, `registry-entry.json` |
| 5. Publish | Manual | ZIP attached to a GitHub release; entry added to the DITA-OT plugin registry |
| 6. Maintain | `./gradlew check -PditaOtVersion=<new>` | The plugin tested against a new DITA-OT release |

On Windows, use `gradlew.bat` instead of `./gradlew`.

## How the tasks fit together

`dev`, `check` and `assemble` are the three entry points. The other tasks run as their dependencies:

```mermaid
flowchart TD
    downloadDitaOt --> installMyPlugin
    packagePlugin --> installMyPlugin
    installMyPlugin --> transform
    installMyPlugin --> validateContent
    transform --> dev
    transform --> verifyOutput
    verifyPluginVersion --> check
    checkLinks --> check
    validateContent --> check
    verifyOutput --> check
    packagePlugin --> checksumPlugin
    checksumPlugin --> registryEntry
    packagePlugin --> assemble
    checksumPlugin --> assemble
    registryEntry --> assemble
```

| Task | Stage | What it does |
|------|-------|--------------|
| `downloadDitaOt` | Set up | Downloads DITA-OT from GitHub releases into `build/dita-ot/dita-ot-<version>` (cached in `~/.dita-ot/cache`) |
| `packagePlugin` | Develop | Zips `src/my-custom-plugin/` into `build/plugin/my-custom-plugin.zip` |
| `installMyPlugin` | Develop | Installs that ZIP into DITA-OT (forced reinstall, so every change is picked up) |
| `transform` | Develop | Transforms `test-content/test.ditamap` with the plugin's transtype into `build/test-output/` |
| `dev` | Develop | Default task: `installMyPlugin`, then `transform` |
| `listPlugins` | Develop | Lists the plugins installed in DITA-OT with their versions, and marks yours |
| `verifyPluginVersion` | Test | Fails if the version in `plugin.xml` differs from `version` in `gradle.properties` |
| `checkLinks` | Test | Checks the links in the test content (`DitaLinkCheckTask`) |
| `validateContent` | Test | Validates the test content with DITA-OT, plugin installed (`DitaOtValidateTask`) |
| `verifyOutput` | Test | Fails if the output pages do not show the plugin's customizations |
| `check` | Test | Runs the four checks above |
| `checksumPlugin` | Release | Writes the SHA-256 of the ZIP to `build/plugin/my-custom-plugin.zip.sha256` |
| `registryEntry` | Release | Writes the registry entry for this version to `build/plugin/registry-entry.json` |
| `assemble` | Release | Runs `packagePlugin`, `checksumPlugin` and `registryEntry` |
| `cleanAll` | Any | Deletes `build/`, including the downloaded DITA-OT |

---

## Stage 1: Set up

### Requirements

- **Java 17 or later** to run the Gradle wrapper (Gradle 9). Nothing else to install: the wrapper downloads Gradle, the build downloads DITA-OT and the DITA-OT Gradle plugin.
- **Internet access** on the first run: Gradle Plugin Portal (the DITA-OT Gradle plugin) and GitHub (DITA-OT releases).

### Get the template

Copy one template folder (Groovy or Kotlin) to the root of your plugin's repository. The template is a standalone build: it does not need the rest of this repository.

### Choose and download DITA-OT

```bash
./gradlew downloadDitaOt
```

- The version comes from `ditaOtVersion` in `gradle.properties` (default `4.4.2`).
- Use another version for one run with `-PditaOtVersion=<version>`. Each version gets its own folder, `build/dita-ot/dita-ot-<version>`, so several versions can live side by side.
- Downloads are cached in `~/.dita-ot/cache`, so `cleanAll` followed by a new build does not download again.
- To check that the build script works without downloading anything: `./gradlew tasks --group "Plugin Development"`.

### Windows notes

- In PowerShell, quote `-P` arguments that contain a dot: `.\gradlew.bat dev "-PditaOtVersion=4.4.2"`. Without quotes, Gradle looks for a task named `.4.2`.
- Long project paths are handled: with DITA-OT 4.x, `dita.bat` can exceed the 8191-character `cmd.exe` limit (exit code 255, "The input line is too long"), and plugin 2.8.8 and later work around it automatically.
- Avoid spaces in the project path.

---

## Stage 2: Develop

### What is in the plugin

The plugin is everything under `src/my-custom-plugin/`. It never depends on Gradle; only the build script does.

| File | Role |
|------|------|
| `plugin.xml` | Plugin descriptor: `id`, `version`, required plugins (`org.dita.html5`), the transtype `my-custom-html` (extends `html5`), and the extension points it uses |
| `build_my-custom-html.xml` | Ant target `dita2my-custom-html`: sets the transtype's parameters, then runs the html5 build. Registered with `<feature extension="ant.import">` |
| `xsl/custom-html5.xsl` | XSLT override, registered with `<feature extension="dita.xsl.html5">`: adds the `my-custom-theme` class to `<body>` |
| `css/custom-style.css` | Stylesheet copied to the output (`args.css`, `args.cssroot`, `args.copycss`, `args.csspath`) |
| `resource/header.xml` | Running header on every topic page (`args.hdr`) |

### Start a new plugin

Rename these consistently; the build fails, or your changes are silently ignored, when one is missed.

1. **Plugin ID**: `id` in `plugin.xml`, and the `${dita.plugin.<id>.dir}` property in `build_<transtype>.xml` (DITA-OT names that property after the ID).
2. **Transtype**, in three places: `<transtype name="...">` in `plugin.xml`, `transtype(...)` in the `transform` task, and the `dita2<transtype>` target in `build_<transtype>.xml`. Rename the Ant file and its `ant.import` entry too.
3. **Plugin folder** `src/my-custom-plugin/`: update `myPluginDir` and `pluginDescriptor` in the build script.
4. **ZIP name** `my-custom-plugin.zip`: `packagePlugin`, `pluginZip`, `checksumPlugin`, and `pluginDownloadUrl` in `gradle.properties`.
5. **Version**: `version` in `gradle.properties` and `<plugin version="...">` in `plugin.xml`, both starting at, for example, `0.1.0`.
6. **Test content** in `test-content/` and the expectations of `verifyOutput` (see [Stage 3](#stage-3-test-and-validate)).

### Adapt an existing plugin

1. Copy the plugin folder (the one that contains `plugin.xml`) to `src/<your-plugin>/`, and point `myPluginDir` and `pluginDescriptor` at it.
2. Set `transtype(...)` in the `transform` task to one of the plugin's transtypes.
3. Set `version` in `gradle.properties` to the plugin's current version. `verifyPluginVersion` reads `<plugin version="...">`, and falls back to the older `<feature extension="package.version" value="..."/>` form, so an existing plugin passes without changes. DITA-OT's own plugins use the `version` attribute: prefer it in new releases.
4. Replace the test content with documents that exercise the plugin, and set `verifyOutput` to the plugin's visible effects.
5. Run `./gradlew check`. This is the baseline before any change.

### Customize DITA-OT the supported way

- **Use extension points and parameters, never copies of DITA-OT's stylesheets.** The parameters of a transtype (`args.css`, `args.hdr`...) are set as Ant properties in the plugin's init target, as in `build_my-custom-html.xml`.
- **Override only XSLT hooks that DITA-OT really calls.** For html5 they are in `plugins/org.dita.html5/xsl/topic.xsl` of your DITA-OT. For example, `mode="addAttributesToBody"` adds attributes to `<body>`. A template in a mode that DITA-OT never applies is ignored without any error: `verifyOutput` is what catches it.
- **Check deprecations.** For example, the `gen-user-header` XSLT hook is deprecated since DITA-OT 3.7 in favor of `args.hdr`, which this template uses.
- **Register every Ant file** with `<feature extension="ant.import" file="..."/>`. Otherwise DITA-OT fails with `Target "dita2..." does not exist`.

### The development loop

```bash
./gradlew dev                 # package, install, transform
./gradlew dev --continuous    # same, again after every saved change
```

1. Edit a file in `src/my-custom-plugin/` (or in `test-content/`).
2. `dev` re-packages the ZIP, reinstalls it into DITA-OT and transforms the test content.
3. Open `build/test-output/index.html`.

The plugin is always installed from the ZIP, the same file users receive, so what you test is what you ship. `transform` declares the ZIP as an input: keep that line, or Gradle reports the task as up to date after a plugin edit and the output is stale.

Debugging:

```bash
./gradlew installMyPlugin --info    # DITA-OT's installation output
./gradlew dev --info                # DITA-OT's transformation output
./gradlew listPlugins               # installed plugins and versions; yours is marked
```

---

## Stage 3: Test and validate

```bash
./gradlew check
```

`check` runs four checks. Any failure fails the build with a message that names the problem.

| Check | Needs DITA-OT | Catches |
|-------|---------------|---------|
| `verifyPluginVersion` | No | `plugin.xml` and `gradle.properties` declare different versions |
| `checkLinks` | No | Broken links and references in the test content (`xref`, `conref`, `topicref`, images) |
| `validateContent` | Yes, with the plugin installed | Invalid test content, reported by DITA-OT's own message codes (for example `[DOTJ012E]`) |
| `verifyOutput` | Yes (after `transform`) | Output that does not show the plugin's work: a missing CSS link, theme class or header |

### Make `verifyOutput` match your plugin

`verifyOutput` checks that each listed page exists and contains each expected text. Set both lists to your plugin's visible effects:

```groovy
pages.set(['topics/overview.html', 'topics/features.html', 'topics/usage.html'])
expectedText.set(['css/custom-style.css', 'my-custom-theme', 'custom-header'])
```

For an output that is not HTML (a PDF plugin, for example), list the output file in `pages` and leave `expectedText` empty: the check then verifies that the file was produced.

### Test other DITA-OT versions

```bash
./gradlew check -PditaOtVersion=4.3.5
```

Run `check` for every DITA-OT version you want to support, then:

- add those versions to the CI matrix (the template READMEs have GitHub Actions and GitLab CI samples);
- set `ditaOtRequirement` in `gradle.properties` to the oldest one (see [Stage 4](#stage-4-build-the-release-files)).

Only claim versions you have tested.

---

## Stage 4: Build the release files

### Before a release

1. Choose the new version with [semantic versioning](https://semver.org/): patch for fixes (`1.0.1`), minor for new features (`1.1.0`), major for incompatible changes (`2.0.0`).
2. Set it in **both** `gradle.properties` (`version=`) and `plugin.xml` (`<plugin version="...">`). `verifyPluginVersion` fails the build if you change only one.
3. Set the publishing properties in `gradle.properties`:

   ```properties
   # Where users download the released ZIP. {version} is replaced by the plugin version.
   pluginDownloadUrl=https://github.com/<owner>/<repo>/releases/download/v{version}/my-custom-plugin.zip
   # Oldest DITA-OT version the plugin supports, as a range on org.dita.base.
   ditaOtRequirement=>=4.4.2
   ```

### Build

```bash
./gradlew check assemble
```

`check` must pass first. `assemble` then writes three files to `build/plugin/`:

| File | Content |
|------|---------|
| `my-custom-plugin.zip` | The plugin, `plugin.xml` at the root of the archive. It is the exact file the tests installed. |
| `my-custom-plugin.zip.sha256` | SHA-256 of the ZIP, in lowercase hexadecimal |
| `registry-entry.json` | This version's entry for the DITA-OT plugin registry |

Example `registry-entry.json`:

```json
{
    "name": "com.example.my-custom-plugin",
    "vers": "1.0.0",
    "deps": [
        {
            "name": "org.dita.base",
            "req": ">=4.4.2"
        }
    ],
    "url": "https://github.com/OWNER/REPO/releases/download/v1.0.0/my-custom-plugin.zip",
    "cksum": "30535d52d0494e66043c04c9600dae932375f584e9440b18841cae318b936d04"
}
```

`registryEntry` warns when `pluginDownloadUrl` still contains the `OWNER/REPO` placeholder.

---

## Stage 5: Publish

There are two ways to distribute the plugin. Both start from the files of Stage 4.

### Option A: publish the ZIP only

Attach `my-custom-plugin.zip` to a release (or host it anywhere). Users install it from its URL or a local copy:

```bash
dita install https://github.com/<owner>/<repo>/releases/download/v1.0.0/my-custom-plugin.zip
```

With the DITA-OT Gradle plugin:

```kotlin
tasks.register<com.github.jyjeanne.DitaOtInstallPluginTask>("installPlugins") {
    ditaOtDir.set(layout.buildDirectory.dir("dita-ot/dita-ot-4.4.2"))
    plugins.set(listOf("https://github.com/<owner>/<repo>/releases/download/v1.0.0/my-custom-plugin.zip"))
}
```

### Option B: publish to the DITA-OT plugin registry

The registry lets users install the plugin by its ID (`dita install com.example.my-custom-plugin`, or `<id>@<version>` for a given version), and DITA-OT refuses a version whose `deps` do not match the user's DITA-OT. It is the [dita-ot/registry](https://github.com/dita-ot/registry) GitHub repository; plugins are listed at [dita-ot.org/plugins](https://www.dita-ot.org/plugins). The official instructions: [Adding plug-ins via the registry](https://www.dita-ot.org/dev/topics/plugins-registry.html).

1. **Create the release.** Tag the commit `v<version>` and create a GitHub release with `build/plugin/my-custom-plugin.zip` attached. Its download URL must be the `url` in `registry-entry.json`.
2. **Check the uploaded file.** Download the release asset and compare its SHA-256 with `my-custom-plugin.zip.sha256`:
   - macOS/Linux: `shasum -a 256 my-custom-plugin.zip`
   - PowerShell: `(Get-FileHash my-custom-plugin.zip).Hash.ToLower()` (`Get-FileHash` prints uppercase; the registry examples use lowercase)
3. **Add the entry to the registry.** Fork `dita-ot/registry`. The plugin's file is `<plugin-id>.json` at the root of the repository (for example `com.example.my-custom-plugin.json`), and holds a JSON **array** with one entry per version.
   - First release: create the file with the entry inside an array, `[ { ...registry-entry.json... } ]`.
   - Later releases: add the new entry to the array. Do not replace older entries: they keep older versions installable on older DITA-OT releases.
   - Optional fields you can add by hand: `description`, `keywords`, `homepage`, `license` (SPDX format, for example `Apache-2.0`).
4. **Open the pull request.** The registry asks for signed-off commits (`git commit -s`) and one pull request per plugin version.

After the merge, users can install the plugin by ID:

```bash
dita install com.example.my-custom-plugin
```

```kotlin
plugins.set(listOf("com.example.my-custom-plugin"))   // DitaOtInstallPluginTask
```

Registry fields, from the DITA-OT documentation:

| Field | Required | Meaning | Set by |
|-------|----------|---------|--------|
| `name` | Yes | Plugin ID | `registryEntry` (from `plugin.xml`) |
| `vers` | Yes | Plugin version (semantic versioning) | `registryEntry` (from `plugin.xml`) |
| `deps` | Yes | Dependencies; `org.dita.base` with a `req` range is the only mandatory one | `registryEntry` (`ditaOtRequirement`) |
| `url` | Yes | Absolute URL of the ZIP | `registryEntry` (`pluginDownloadUrl`) |
| `cksum` | No | SHA-256 of the ZIP | `registryEntry` (from `checksumPlugin`) |
| `description`, `keywords`, `homepage`, `license` | No | Metadata shown in the registry | By hand |

---

## Stage 6: Maintain

### A new DITA-OT release is out

1. `./gradlew check -PditaOtVersion=<new>`.
2. Fix what fails, usually an XSLT hook or a parameter that changed (read the DITA-OT release notes for deprecations).
3. Add the version to the CI matrix. When it becomes your main target, set it as `ditaOtVersion` in `gradle.properties`.
4. If you drop support for older DITA-OT versions, raise `ditaOtRequirement`, then release a new version (Stages 4 and 5).

### Fix a bug or add a feature

1. Add test content that shows the problem or the feature, and extend `verifyOutput` to check it.
2. Develop with `./gradlew dev --continuous` until `./gradlew check` passes.
3. Release a new version: patch for a fix, minor for a feature (Stages 4 and 5). Publish a new registry entry; never change a released ZIP or its entry.

### Keep the build current

- Update the DITA-OT Gradle plugin version in the `plugins` block, and the Gradle wrapper with `./gradlew wrapper --gradle-version <version>`. Dependabot can open these pull requests automatically.
- Run `./gradlew check` after each update.

### Release checklist

- [ ] Version bumped in `gradle.properties` and `plugin.xml`
- [ ] `pluginDownloadUrl` and `ditaOtRequirement` correct in `gradle.properties`
- [ ] `./gradlew check` passes for every supported DITA-OT version
- [ ] `./gradlew assemble` run; `registry-entry.json` reviewed
- [ ] Commit tagged `v<version>`; GitHub release created with the ZIP attached
- [ ] SHA-256 of the downloaded release asset matches `my-custom-plugin.zip.sha256`
- [ ] Entry added to `<plugin-id>.json` in a fork of `dita-ot/registry`; signed-off pull request opened

---

## Troubleshooting

| Symptom | Cause and fix |
|---------|---------------|
| `plugin.xml declares version 1.0.0, the build declares 1.1.0` | The two versions differ. Set the same version in `gradle.properties` and `plugin.xml`. |
| `Target "dita2<transtype>" does not exist` | The Ant file is not registered. Add `<feature extension="ant.import" file="build_<transtype>.xml"/>` to `plugin.xml`. |
| `verifyOutput`: `does not contain 'my-custom-theme'` | The XSLT override is not applied: check the `dita.xsl.html5` feature in `plugin.xml`, and that the overridden mode or template is one DITA-OT calls. |
| `verifyOutput`: `does not contain 'css/custom-style.css'` | The CSS parameters are not applied: set them as Ant properties in the init target of `build_<transtype>.xml`. |
| The output does not change after a plugin edit | `transform` lost its `inputs.file(pluginZip)` line, so Gradle considers it up to date. Restore the line, or run `./gradlew cleanAll dev`. |
| `Task '.4.2' not found` (PowerShell) | Quote the argument: `"-PditaOtVersion=4.4.2"`. |
| Exit code 255, "The input line is too long" (Windows) | The `dita.bat` command line exceeds 8191 characters. Plugin 2.8.8 and later shorten it automatically; with an older version, move the project to a shorter path. |
| `listPlugins` does not show your plugin | It is not installed yet. Run `./gradlew installMyPlugin listPlugins`. |
| `registryEntry` warns about `OWNER/REPO` | Set `pluginDownloadUrl` in `gradle.properties` before publishing. |

## See also

- [DITA-OT: Creating custom plug-ins](https://www.dita-ot.org/dev/topics/custom-plugins.html)
- [DITA-OT: Plug-in configuration file (`plugin.xml`)](https://www.dita-ot.org/dev/topics/plugin-configfile.html)
- [DITA-OT: Adding plug-ins via the registry](https://www.dita-ot.org/dev/topics/plugins-registry.html)
- [DITA-OT Gradle plugin README](../README.md): every task type and option
