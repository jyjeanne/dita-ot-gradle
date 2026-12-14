# Custom DITA-OT Plugin Development Example (Kotlin DSL)

Kotlin DSL version of [`examples/custom-plugin-dev`](../custom-plugin-dev). It uses the same plugin source, test content and tasks, written in `build.gradle.kts`.

## Quick Start

```bash
# Run development build (download DITA-OT, install plugin, transform)
./gradlew dev

# Auto-rebuild when files change
./gradlew dev --continuous
```

On Windows, use `gradlew.bat` instead of `./gradlew`.

## Project Structure

```
custom-plugin-dev-kotlin/
├── build.gradle.kts                # Gradle build configuration (Kotlin DSL)
├── settings.gradle.kts             # Project name
├── gradle.properties               # DITA-OT version and configuration cache
├── src/
│   └── my-custom-plugin/           # Your plugin source (same as the Groovy example)
│       ├── plugin.xml              # Plugin descriptor
│       ├── css/custom-style.css    # Custom styles
│       └── xsl/custom-html5.xsl    # XSLT overrides
└── test-content/                   # Test DITA content
    ├── test.ditamap
    └── topics/
```

## Available Tasks

| Task | Description |
|------|-------------|
| `downloadDitaOt` | Download DITA-OT from GitHub releases |
| `installMyPlugin` | Install your plugin into DITA-OT |
| `transform` | Transform the test content with the plugin |
| `dev` | Full development cycle (install, then transform) |
| `listPlugins` | List installed DITA-OT plugins |
| `cleanAll` | Clean all build outputs |

## Customizing for Your Plugin

1. Set the plugin ID and transtype in `src/my-custom-plugin/plugin.xml`.
2. Set `transtype(...)` in the `transform` task of `build.gradle.kts` to match.
3. Run `./gradlew dev`.

Change the DITA-OT version with `-PditaOtVersion=<version>` or in `gradle.properties`.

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

variables:
  DITA_OT_VERSION: "4.4.2"   # add each DITA-OT version you support
  HOME: "$CI_PROJECT_DIR/.home"   # the plugin caches DITA-OT under ~/.dita-ot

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
- The cache stores DITA-OT's download cache (`~/.dita-ot/cache`). GitLab caches only folders inside the project, so the example sets `HOME` to a project folder. On GitHub, the cache path is `~/.dita-ot/cache` directly.
- Only 4.4.2 is tested in these examples. Add a version to the matrix or variable only after `./gradlew transform -PditaOtVersion=<version>` passes locally.
- `check` runs `verifyPluginVersion`, so a mismatch between `plugin.xml` and `gradle.properties` fails the job before the transformation starts.
