# CLAUDE.md

@AGENTS.md

## Claude Code notes

- Run Gradle through the wrapper: `./gradlew` on macOS/Linux, `.\gradlew.bat` on Windows. Do not use a system `gradle`.
- The first `./gradlew dev` downloads DITA-OT and can take several minutes. Run it in the background, then check the log, rather than waiting on a foreground call.
- To check build changes without downloading DITA-OT, run `./gradlew tasks --group "Plugin Development"`.
- After a transform, read `build/test-output/index.html` and check the CSS link before reporting success.
- Kotlin DSL script errors show up as `w: ...build.gradle.kts` warnings or a configuration failure. Read the first error line before changing anything.
