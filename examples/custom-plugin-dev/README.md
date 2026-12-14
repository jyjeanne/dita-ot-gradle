# Custom DITA-OT Plugin Development Example

This example demonstrates how to develop and test a custom DITA-OT plugin using the DITA-OT Gradle Plugin.

## Quick Start

```bash
# Run development build (download DITA-OT, install plugin, transform)
./gradlew dev

# Auto-rebuild when files change
./gradlew dev --continuous
```

## Project Structure

```
custom-plugin-dev/
├── build.gradle                    # Gradle build configuration
├── README.md                       # This file
├── src/
│   └── my-custom-plugin/           # Your plugin source
│       ├── plugin.xml              # Plugin descriptor
│       ├── css/
│       │   └── custom-style.css    # Custom styles
│       └── xsl/
│           └── custom-html5.xsl    # XSLT overrides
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
# Download and extract DITA-OT (only needed once)
./gradlew extractDitaOt
```

### 2. Development Cycle

```bash
# Install plugin and run test transformation
./gradlew dev

# Or with continuous build (auto-rebuilds on file changes)
./gradlew dev --continuous
```

### 3. Debugging

```bash
# View detailed installation logs
./gradlew installMyPlugin --info

# List installed plugins
./gradlew listPlugins
```

## Available Tasks

| Task | Description |
|------|-------------|
| `downloadDitaOt` | Download DITA-OT from GitHub releases |
| `extractDitaOt` | Extract DITA-OT zip archive |
| `installMyPlugin` | Install your plugin into DITA-OT |
| `transform` | Transform the test content with the plugin |
| `dev` | Full development cycle |
| `listPlugins` | List installed plugins |
| `cleanAll` | Clean all build outputs |

## Customizing for Your Plugin

### 1. Update Plugin ID

Edit `src/my-custom-plugin/plugin.xml`:

```xml
<plugin id="com.yourcompany.your-plugin">
  ...
</plugin>
```

### 2. Update Transtype Name

```xml
<transtype name="your-transtype" extends="html5" desc="Your description">
  ...
</transtype>
```

### 3. Update build.gradle

```groovy
task transform(type: com.github.jyjeanne.DitaOtTask, dependsOn: installMyPlugin) {
    transtype 'your-transtype'  // Match your plugin's transtype
    ...
}
```

## Plugin Development Tips

1. **Use `--continuous` mode** for rapid iteration
2. **Check logs with `--info`** when debugging installation issues
3. **Test with different DITA-OT versions**: `./gradlew dev -PditaOtVersion=4.1.0`
4. **Clean rebuild** if plugin changes don't take effect: `./gradlew cleanAll dev`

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

## Resources

- [DITA-OT Plugin Development Guide](https://www.dita-ot.org/dev/topics/plugin-development.html)
- [DITA-OT Gradle Plugin Documentation](../../README.md)
- [DITA-OT Plugin Registry](https://www.dita-ot.org/plugins)
