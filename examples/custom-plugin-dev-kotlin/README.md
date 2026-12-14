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
