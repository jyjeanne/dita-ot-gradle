# Custom DITA-OT Plugin Development Example (Kotlin DSL)

Kotlin DSL version of [`examples/custom-plugin-dev`](../custom-plugin-dev). It uses the same plugin source, test content and tasks, written in `build.gradle.kts`.

The whole life cycle (set up, develop, test, release, publish, maintain) is described in the [plugin life cycle guide](../../docs/PLUGIN_LIFECYCLE.md).

## Quick Start

```bash
# Run development build (download DITA-OT, install plugin, transform)
./gradlew dev

# Auto-rebuild when files change
./gradlew dev --continuous

# Check everything: version, links, content, output
./gradlew check

# Build the release files: ZIP, SHA-256, registry entry
./gradlew assemble
```

On Windows, use `gradlew.bat` instead of `./gradlew`.

## Project Structure

```
custom-plugin-dev-kotlin/
├── build.gradle.kts                # Gradle build configuration (Kotlin DSL)
├── settings.gradle.kts             # Project name
├── gradle.properties               # DITA-OT version, plugin version, publishing settings
├── src/
│   └── my-custom-plugin/           # Your plugin source (same as the Groovy example)
│       ├── plugin.xml              # Plugin descriptor (id, version, transtype)
│       ├── build_my-custom-html.xml # Ant target: CSS and header parameters
│       ├── css/custom-style.css    # Custom styles
│       ├── resource/header.xml     # Running header (args.hdr)
│       └── xsl/custom-html5.xsl    # XSLT override
└── test-content/                   # Test DITA content
    ├── test.ditamap
    └── topics/
```

## Available Tasks

| Task | Description |
|------|-------------|
| `downloadDitaOt` | Download DITA-OT from GitHub releases |
| `packagePlugin` | Package the plugin as a ZIP file |
| `installMyPlugin` | Install your plugin (the ZIP) into DITA-OT |
| `transform` | Transform the test content with the plugin |
| `dev` | Full development cycle (install, then transform) |
| `verifyPluginVersion` | Check that `plugin.xml` declares the project version |
| `checkLinks` | Check the links in the test content |
| `validateContent` | Validate the test content with DITA-OT |
| `verifyOutput` | Check that the output shows the plugin's CSS, theme class and header |
| `check` | Run the four checks above |
| `checksumPlugin` | Write the SHA-256 of the plugin ZIP |
| `registryEntry` | Write the DITA-OT plugin registry entry |
| `assemble` | Build the ZIP, the checksum and the registry entry |
| `listPlugins` | List installed DITA-OT plugins and their versions |
| `cleanAll` | Clean all build outputs, including the downloaded DITA-OT |

## Customizing for Your Plugin

1. Set the plugin ID and version in `src/my-custom-plugin/plugin.xml` (`<plugin id="..." version="...">`), and the same version in `gradle.properties`.
2. Replace `com.example.my-custom-plugin` in the `${dita.plugin.<id>.dir}` properties of `build_my-custom-html.xml`.
3. Set the transtype in `plugin.xml`, in the `dita2<transtype>` Ant target, and in `transtype(...)` of the `transform` task.
4. Set `verifyOutput` (`pages` and `expectedText`) to your plugin's visible effects.
5. Run `./gradlew check`.

Change the DITA-OT version with `-PditaOtVersion=<version>` or in `gradle.properties`. The full list of what to rename, and how to bring an existing plugin into the template, is in the [plugin life cycle guide](../../docs/PLUGIN_LIFECYCLE.md#stage-2-develop).

## Release

Set the new version in `gradle.properties` and `plugin.xml`, set `pluginDownloadUrl` and `ditaOtRequirement` in `gradle.properties`, then run `./gradlew check assemble`. `build/plugin/` then holds the ZIP, its SHA-256 and `registry-entry.json` for the [DITA-OT plugin registry](https://github.com/dita-ot/registry). The publishing steps are in the [plugin life cycle guide](../../docs/PLUGIN_LIFECYCLE.md#stage-5-publish).

## Automate with CI

The build runs the same way on a CI server. The workflows below check the plugin version, transform the test content, package the plugin, and keep the output as build artifacts. They use the wrapper, so no Gradle install is needed.

### GitHub Actions

Save as `.github/workflows/plugin-ci.yml`:

```yaml
name: Plugin CI

on:
  push:
  pull_request:
  workflow_dispatch:

jobs:
  build:
    runs-on: ubuntu-latest
    strategy:
      fail-fast: false
      matrix:
        dita-ot-version: ['4.4.2']   # add each DITA-OT version you support
    steps:
      - uses: actions/checkout@v4

      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: '17'

      - name: Cache downloaded DITA-OT
        uses: actions/cache@v4
        with:
          path: ~/.dita-ot/cache
          key: dita-ot-${{ matrix.dita-ot-version }}

      - name: Check version and transform the test content
        run: ./gradlew check transform -PditaOtVersion=${{ matrix.dita-ot-version }}

      - name: Package the plugin
        run: ./gradlew assemble -PditaOtVersion=${{ matrix.dita-ot-version }}

      - name: Keep the plugin and the output
        if: always()
        uses: actions/upload-artifact@v4
        with:
          name: plugin-dita-ot-${{ matrix.dita-ot-version }}
          path: |
            build/plugin/
            build/test-output/
```

### GitLab CI

Save as `.gitlab-ci.yml`:

```yaml
image: eclipse-temurin:17-jdk

stages:
  - build
  - package

variables:
  DITA_OT_VERSION: "4.4.2"   # add each DITA-OT version you support
  # The plugin caches DITA-OT under <user.home>/.dita-ot. Setting HOME does not move
  # user.home on Linux (Java reads it from the user account), so set it for the JVM.
  JAVA_TOOL_OPTIONS: "-Duser.home=$CI_PROJECT_DIR/.home"

cache:
  paths:
    - .home/.dita-ot/cache/

build:
  stage: build
  before_script:
    - chmod +x ./gradlew
  script:
    - ./gradlew check transform -PditaOtVersion=$DITA_OT_VERSION
  artifacts:
    when: always
    paths:
      - build/test-output/

package:
  stage: package
  before_script:
    - chmod +x ./gradlew
  script:
    - ./gradlew assemble -PditaOtVersion=$DITA_OT_VERSION
  artifacts:
    paths:
      - build/plugin/
```

Notes:
- `./gradlew` must be executable in the repository. On Windows, run `git update-index --chmod=+x gradlew` once and commit. The `chmod` lines in the GitLab example cover the other case.
- The cache stores DITA-OT's download cache (`~/.dita-ot/cache`). GitLab caches only folders inside the project, so the example points the JVM's `user.home` to a project folder with `JAVA_TOOL_OPTIONS` (setting `HOME` is not enough: on Linux, Java reads the home folder from the user account). On GitHub, the cache path is `~/.dita-ot/cache` directly.
- Only 4.4.2 is tested in these examples. Add a version to the matrix or variable only after `./gradlew transform -PditaOtVersion=<version>` passes locally.
- `check` runs `verifyPluginVersion`, `checkLinks`, `validateContent` and `verifyOutput` (which runs `transform`), so the job fails when the versions differ, the content is invalid, or the output lacks the plugin's customizations.
