/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:06.254169
+ Revised: 	2026/12/01 11:18:06.254169
*/

// Clean-code checks every module runs under `check` (docs/development.md):
// ktlint (style), detekt (size, parameters, nesting and complexity numbers
// from config/detekt/detekt.yml) and the source size check (files over 500
// lines, Boolean flag parameters). The tools run from their own command-line
// jars, so their Kotlin compilers never meet the build's.

val catalog = extensions.getByType<VersionCatalogsExtension>().named("libs")
val ktlintTool: Configuration by configurations.creating
val detektTool: Configuration by configurations.creating

dependencies {
    ktlintTool(catalog.findLibrary("ktlint-cli").get()) {
        attributes { attribute(Bundling.BUNDLING_ATTRIBUTE, objects.named(Bundling.EXTERNAL)) }
    }
    detektTool(catalog.findLibrary("detekt-cli").get())
}

val sourceGlobs = listOf("src/**/*.kt", "*.kts", "!build/**")
val detektConfig = rootProject.layout.projectDirectory.file("config/detekt/detekt.yml")

val ktlintCheck by tasks.registering(JavaExec::class) {
    group = "verification"
    description = "Checks Kotlin style with ktlint."
    classpath = ktlintTool
    mainClass.set("com.pinterest.ktlint.Main")
    workingDir = projectDir
    args = listOf("--relative") + sourceGlobs
    inputs.files(fileTree("src") { include("**/*.kt") }, fileTree(".") { include("*.kts") })
    inputs.file(rootProject.layout.projectDirectory.file(".editorconfig"))
    outputs.upToDateWhen { true }
}

tasks.register<JavaExec>("ktlintFormat") {
    group = "formatting"
    description = "Fixes Kotlin style with ktlint (check the diff afterwards)."
    classpath = ktlintTool
    mainClass.set("com.pinterest.ktlint.Main")
    workingDir = projectDir
    args = listOf("--relative", "--format") + sourceGlobs
}

val detektCheck by tasks.registering(JavaExec::class) {
    group = "verification"
    description = "Checks the clean-code numbers with detekt."
    classpath = detektTool
    mainClass.set("io.gitlab.arturbosch.detekt.cli.Main")
    val sources = file("src")
    args =
        listOf(
            "--input", sources.path,
            "--config", detektConfig.asFile.path,
            "--build-upon-default-config",
            "--max-issues", "0",
        )
    inputs.dir(sources).optional()
    inputs.file(detektConfig)
    outputs.upToDateWhen { true }
    onlyIf { sources.exists() }
}

val sourceSizeCheck by tasks.registering(SourceSizeCheck::class) {
    group = "verification"
    description = "Refuses Kotlin files over 500 lines and Boolean flag parameters."
    sources.from(fileTree("src") { include("**/*.kt") })
}

tasks.matching { it.name == "check" }.configureEach {
    dependsOn(ktlintCheck, detektCheck, sourceSizeCheck)
}
