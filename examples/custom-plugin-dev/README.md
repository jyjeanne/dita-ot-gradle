# Custom DITA-OT Plugin Development Example

A template for developing, testing and releasing a custom DITA-OT plugin with the DITA-OT Gradle Plugin (Groovy DSL). The Kotlin DSL version is [`examples/custom-plugin-dev-kotlin`](../custom-plugin-dev-kotlin).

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
custom-plugin-dev/
├── build.gradle                    # Gradle build configuration
├── gradle.properties               # DITA-OT version, plugin version, publishing settings
├── README.md                       # This file
├── src/
│   └── my-custom-plugin/           # Your plugin source
│       ├── plugin.xml              # Plugin descriptor (id, version, transtype)
│       ├── build_my-custom-html.xml # Ant target: CSS and header parameters
│       ├── css/
│       │   └── custom-style.css    # Custom styles
│       ├── resource/
│       │   └── header.xml          # Running header (args.hdr)
│       └── xsl/
│           └── custom-html5.xsl    # XSLT override
└── test-content/                   # Test DITA content
    ├── test.ditamap
    └── topics/
        ├── overview.dita
        ├── features.dita
        └── usage.dita
```

## Development Workflow

### 1. Initial Setup

```bash
# Download and extract DITA-OT (only needed once; downloads are cached in ~/.dita-ot/cache)
./gradlew downloadDitaOt
```

### 2. Development Cycle

```bash
# Install plugin and run test transformation
./gradlew dev

# Or with continuous build (auto-rebuilds on file changes)
./gradlew dev --continuous
```

### 3. Test and Validate

```bash
./gradlew check
```

`check` runs four checks and fails the build on any problem:

- `verifyPluginVersion`: `plugin.xml` and `gradle.properties` declare the same version.
- `checkLinks`: the links in the test content are valid.
- `validateContent`: DITA-OT validates the test content, with the plugin installed.
- `verifyOutput`: the topic pages contain the plugin's CSS link, theme class and header.

### 4. Build the Release Files

Set the new version in `gradle.properties` (`version=`) and in `plugin.xml` (`<plugin version="...">`), set `pluginDownloadUrl` and `ditaOtRequirement` in `gradle.properties`, then:

```bash
./gradlew check assemble
```

`build/plugin/` then holds `my-custom-plugin.zip`, its SHA-256 (`my-custom-plugin.zip.sha256`) and `registry-entry.json`, the entry to add to the [DITA-OT plugin registry](https://github.com/dita-ot/registry). The publishing steps are in the [plugin life cycle guide](../../docs/PLUGIN_LIFECYCLE.md#stage-5-publish).

### 5. Debugging

```bash
# View detailed installation logs
./gradlew installMyPlugin --info

# List installed plugins and their versions
./gradlew listPlugins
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
| `listPlugins` | List installed plugins and their versions |
| `cleanAll` | Clean all build outputs, including the downloaded DITA-OT |

## Customizing for Your Plugin

### 1. Update Plugin ID and Version

Edit `src/my-custom-plugin/plugin.xml`:

```xml
<plugin id="com.yourcompany.your-plugin" version="0.1.0">
  ...
</plugin>
```

Set the same version in `gradle.properties` (`version=0.1.0`), and replace `com.example.my-custom-plugin` in the `${dita.plugin.<id>.dir}` properties of `build_my-custom-html.xml`.

### 2. Update Transtype Name

```xml
<transtype name="your-transtype" extends="html5" desc="Your description">
  ...
</transtype>
```

The transtype name also appears in the Ant target `dita2your-transtype` (rename `build_my-custom-html.xml` and its `ant.import` entry too) and in the `transform` task.

### 3. Update build.gradle

```groovy
task transform(type: com.github.jyjeanne.DitaOtTask, dependsOn: installMyPlugin) {
    transtype 'your-transtype'  // Match your plugin's transtype
    ...
}
```

Then set `verifyOutput` to your plugin's visible effects (`pages` and `expectedText`). The full list of what to rename, and how to bring an existing plugin into the template, is in the [plugin life cycle guide](../../docs/PLUGIN_LIFECYCLE.md#stage-2-develop).

## Plugin Development Tips

1. **Use `--continuous` mode** for rapid iteration
2. **Check logs with `--info`** when debugging installation issues
3. **Test with different DITA-OT versions**: `./gradlew check -PditaOtVersion=4.3.5`
4. **Clean rebuild** if plugin changes don't take effect: `./gradlew cleanAll dev`
5. **Run `./gradlew check` before each commit**: it fails when the plugin's customizations are missing from the output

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

## Resources

- [DITA-OT Plugin Development Guide](https://www.dita-ot.org/dev/topics/plugin-development.html)
- [DITA-OT Gradle Plugin Documentation](../../README.md)
- [DITA-OT Plugin Registry](https://www.dita-ot.org/plugins)
