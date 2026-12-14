# AGENTS.md

Guidance for AI coding agents working on this DITA-OT plugin template (Groovy DSL). Read this before changing files.

## What this project is

A minimal DITA-OT plugin, `com.example.my-custom-plugin`, that adds the transtype `my-custom-html` (extends `html5`), with a custom XSLT override and custom CSS. The Gradle build (`build.gradle`) downloads DITA-OT, packages the plugin as a ZIP, installs it, and transforms the test content with it.

The plugin itself never depends on Gradle. Only `build.gradle` does.

## Layout

```
custom-plugin-dev/
├── build.gradle                  Gradle build (Groovy DSL): all tasks
├── settings.gradle               Project name
├── gradle.properties             ditaOtVersion=4.4.2, configuration cache on
├── gradlew, gradlew.bat          Gradle wrapper (use gradlew.bat on Windows)
├── src/my-custom-plugin/         THE PLUGIN SOURCE (what users install)
│   ├── plugin.xml                plugin id, transtype, ant.import, XSLT override
│   ├── build_my-custom-html.xml  Ant target dita2my-custom-html, CSS properties
│   ├── xsl/custom-html5.xsl      XSLT override
│   └── css/custom-style.css      copied to the output
├── test-content/                 DITA test content (not part of the plugin)
│   ├── test.ditamap
│   └── topics/
├── README.md                     Human-facing guide
└── build/                        GENERATED. Never edit.
```

## Tasks

| Task | What it does |
|------|--------------|
| `./gradlew dev` | Default task. Runs `installMyPlugin` then `transform`. |
| `./gradlew transform` | Transforms `test-content/test.ditamap` to `my-custom-html` in `build/test-output/`. |
| `./gradlew installMyPlugin` | Installs `build/plugin/my-custom-plugin.zip` into DITA-OT (force reinstall). |
| `./gradlew packagePlugin` | Zips `src/my-custom-plugin` into `build/plugin/my-custom-plugin.zip`. |
| `./gradlew verifyPluginVersion` | Checks that `plugin.xml` (`package.version`) matches `version` in `gradle.properties`. Part of `check`. |
| `./gradlew checksumPlugin` | Writes the SHA-256 of the ZIP to `build/plugin/my-custom-plugin.zip.sha256`. Part of `assemble`. |
| `./gradlew check` / `assemble` | Lifecycle tasks from the `base` plugin. `check` runs `verifyPluginVersion`; `assemble` runs `packagePlugin` and `checksumPlugin`. |
| `./gradlew downloadDitaOt` | Downloads and extracts DITA-OT into `build/dita-ot/dita-ot-<version>`. |
| `./gradlew listPlugins` | Lists the plugins installed in that DITA-OT. |
| `./gradlew cleanAll` | Deletes `build/`, including the downloaded DITA-OT. |

Useful flags:
- `-PditaOtVersion=<version>` tests another DITA-OT version, for example `./gradlew dev -PditaOtVersion=4.4.2`. The default comes from `gradle.properties`.
- `--info` shows DITA-OT's output and plugin-installation details.
- `./gradlew tasks --group "Plugin Development"` lists the tasks without running them.

## Workflow for a change

1. Edit files under `src/my-custom-plugin/` (or the test content in `test-content/`).
2. Run `./gradlew dev` (`gradlew.bat dev` on Windows).
3. Inspect `build/test-output/`. `index.html` links `css/custom-style.css` when the CSS settings are correct.

The first run downloads DITA-OT and takes several minutes. Later runs reuse it.

## Rules when editing

- **Never edit `build/`.** It is generated.
- **Transtype name must match in three places:** the `transtype name=` in `plugin.xml`, the `transtype(...)` argument in the `transform` task, and the `dita2<transtype>` target in `build_<transtype>.xml`.
- **Every new Ant file must be registered.** A `build_*.xml` file is loaded only when `plugin.xml` contains `<feature extension="ant.import" file="..."/>`. Without it, DITA-OT fails with `Target "dita2..." does not exist`.
- **CSS options are Ant properties** in `build_my-custom-html.xml` (`args.cssroot`, `args.css`, `args.copycss`, `args.csspath`). Do not move them into `dita.conductor.html5.param` in `plugin.xml`. They were not applied there.
- **Override as little as possible.** Use extension points and parameters. Do not copy DITA-OT core stylesheets.
- **Keep the script variable named `ditaOtHome`, not `ditaOtDir`.** Inside a task block, `ditaOtDir` is the task's own property, so a script variable with that name is shadowed and the value is lost.
- **`transform` must keep its ZIP input** (`inputs.file(...)`). Without it, Gradle reports the task up to date after a plugin edit and the output is stale.
- **Install the plugin from the ZIP, not from the folder.** DITA-OT fails to expand a folder.

## Windows

- Use `gradlew.bat`. In PowerShell, quote `-P` arguments: `.\gradlew.bat dev "-PditaOtVersion=4.2.3"`. Without quotes, the dot splits the version and Gradle looks for a task named `.2.3`.
- The plugin shortens the `dita.bat` command line when it exceeds the cmd.exe limit (8191 characters). Do not work around this by hand.
- Avoid paths with spaces. Version 2.8.8 of the plugin does not quote the DITA-OT path for `dita.bat` in some cases. A `subst` drive is the known workaround.

## What this template does not include

There are no tasks for validating content (`DitaOtValidateTask`), checking links (`DitaLinkCheckTask`), verifying output, or a DITA-OT version matrix in CI. Add them to the build script if the task needs them. Do not describe them as existing.

## Verifying a change

- `./gradlew dev` must finish with `BUILD SUCCESSFUL` and produce `build/test-output/index.html`.
- Check that `build/test-output/css/custom-style.css` exists and is linked from `index.html`.
- If you changed the Gradle script, first run `./gradlew tasks --group "Plugin Development"`, which configures the build without downloading DITA-OT.

## Git

- Do not commit `build/`, `.gradle/`, or downloaded DITA-OT files.
- Commit only when asked.
