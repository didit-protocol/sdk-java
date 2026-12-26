import net.ltgt.gradle.errorprone.CheckSeverity
import net.ltgt.gradle.errorprone.errorprone

plugins {
  `java-library`
  jacoco
  alias(libs.plugins.errorprone)
  alias(libs.plugins.spotless)
  alias(libs.plugins.maven.publish)
}

description = "The official Didit Java and Kotlin library for the Didit API."

// The compiler runs on JDK 21 (errorprone needs it) and emits Java 11 bytecode. Tests run on the
// JDK given by -PtestJavaVersion (CI runs 11, 17, 21 and 25).
val compileJdk = 21
val testJdk = providers.gradleProperty("testJavaVersion").map(String::toInt).orElse(compileJdk)
val disableCoverage =
  providers
    .gradleProperty("disableCoverage")
    .map { it.isEmpty() || it.equals("true", ignoreCase = true) }
    .getOrElse(false)

java { toolchain { languageVersion = JavaLanguageVersion.of(compileJdk) } }

dependencies {
  api(libs.jackson.databind)
  api(libs.jspecify)

  errorprone(libs.errorprone.core)
  errorprone(libs.nullaway)

  testImplementation(platform(libs.junit.bom))
  testImplementation(libs.junit.jupiter)
  testImplementation(libs.jqwik)
  testRuntimeOnly(libs.junit.launcher)
}

tasks.withType<JavaCompile>().configureEach {
  options.release = 11
  options.encoding = "UTF-8"
  options.isFork = true
  options.forkOptions.memoryMaximumSize = "3g"
  options.compilerArgs.addAll(listOf("-Xlint:all", "-Xlint:-processing", "-Werror", "-parameters"))
  options.errorprone {
    check("NullAway", CheckSeverity.ERROR)
    option("NullAway:OnlyNullMarked", "true")
    option("NullAway:JSpecifyMode", "true")
    // Generated files repeat simple names such as Builder in nested classes on purpose.
    disable("SameNameButDifferent")
    // Generated builders and union accessors are intentionally symmetric.
    disable("InlineMeSuggester")
    // Generated enums nest a type named Error (SsoRequiredError.Error), as the spec names it.
    disable("AvoidCommonTypeNames")
  }
}

tasks.named<JavaCompile>("compileTestJava") {
  options.errorprone {
    // Tests stub nullable values and use reflection over the generated API.
    disable("NullAway")
    // Style checks that only add noise to test code.
    disable("StringSplitter", "CanonicalDuration", "InputStreamSlowMultibyteRead")
  }
}

tasks.withType<Javadoc>().configureEach {
  (options as StandardJavadocDocletOptions).apply {
    encoding = "UTF-8"
    addStringOption("Xdoclint:all,-missing", "-quiet")
    addBooleanOption("Xwerror", true)
    links("https://docs.oracle.com/en/java/javase/11/docs/api/")
  }
  isFailOnError = true
  maxMemory = "2g"
}

// Publish the handwritten API. Generated classes remain in the library and sources jars.
tasks.javadoc {
  exclude("me/didit/types/**", "me/didit/resources/**")
  classpath += sourceSets.main.get().output
}

// Keep doclint and -Werror coverage for the entire SDK in CI.
tasks.register<Javadoc>("fullJavadoc") {
  source(sourceSets.main.get().allJava)
  classpath = sourceSets.main.get().compileClasspath
  destinationDir = layout.buildDirectory.dir("docs/fullJavadoc").get().asFile
}

tasks.test {
  useJUnitPlatform { excludeTags("live") }
  javaLauncher = javaToolchains.launcherFor {
    languageVersion = testJdk.map(JavaLanguageVersion::of)
  }
  maxHeapSize = "768m"
  maxParallelForks = (Runtime.getRuntime().availableProcessors() / 2).coerceAtLeast(1)
  systemProperty("didit.repoRoot", rootDir.absolutePath)
  // The contract tests read openapi/ directly: a sync that changes only a document (such as
  // authentication.json, which generates no code) must still rerun them instead of using the cache.
  inputs.dir("openapi").withPathSensitivity(PathSensitivity.RELATIVE)
  testLogging {
    events("failed", "skipped")
    exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
  }
  extensions.configure<JacocoTaskExtension> { isEnabled = !disableCoverage }
  if (!disableCoverage) {
    finalizedBy(tasks.jacocoTestReport)
  }
}

// Opt-in smoke tests against a sandbox application; they skip themselves without
// DIDIT_SANDBOX_API_KEY.
tasks.register<Test>("liveTest") {
  description = "Runs the live sandbox smoke tests (needs DIDIT_SANDBOX_API_KEY)."
  group = "verification"
  testClassesDirs = sourceSets.test.get().output.classesDirs
  classpath = sourceSets.test.get().runtimeClasspath
  useJUnitPlatform { includeTags("live") }
  systemProperty("didit.repoRoot", rootDir.absolutePath)
}

// Coverage gate for the hand-written core (DESIGN 11): 90 % of lines.
val coreClasses =
  sourceSets.main.map { main ->
    main.output.classesDirs.asFileTree.matching {
      include(
        "me/didit/*.class",
        "me/didit/core/**",
        "me/didit/errors/**",
        "me/didit/webhooks/**",
        "me/didit/authentication/**",
      )
    }
  }

tasks.jacocoTestReport {
  dependsOn(tasks.test)
  classDirectories.setFrom(coreClasses)
  reports {
    xml.required = true
    html.required = true
  }
}

tasks.jacocoTestCoverageVerification {
  dependsOn(tasks.test)
  classDirectories.setFrom(coreClasses)
  violationRules {
    rule {
      limit {
        counter = "LINE"
        minimum = "0.90".toBigDecimal()
      }
    }
  }
}

tasks.check { dependsOn(tasks.jacocoTestCoverageVerification) }

// The generated layer is checked by regenerating it (codegen/generate.py --check), not formatted.
spotless {
  java {
    target("src/**/*.java", "examples/src/**/*.java")
    targetExclude(
      "src/main/java/me/didit/resources/**",
      "src/main/java/me/didit/types/**",
      "src/test/java/me/didit/resources/**",
    )
    googleJavaFormat(libs.versions.google.java.format.get())
  }
  kotlin {
    target("examples/src/**/*.kt")
    ktfmt().googleStyle()
  }
  kotlinGradle {
    target("*.gradle.kts", "examples/*.gradle.kts")
    ktfmt().googleStyle()
  }
}

tasks.register<Exec>("generate") {
  description = "Regenerates the generated layer from openapi/."
  group = "build"
  commandLine("python3", "codegen/generate.py")
}

tasks.register<Exec>("checkGenerated") {
  description = "Fails when the committed generated code differs from openapi/."
  group = "verification"
  commandLine("python3", "codegen/generate.py", "--check")
}

mavenPublishing {
  publishToMavenCentral()
  if (providers.gradleProperty("signingInMemoryKey").isPresent) {
    signAllPublications()
  }
  coordinates("me.didit", "didit-java", version.toString())
  pom {
    name = "Didit Java SDK"
    description = project.description
    inceptionYear = "2026"
    url = "https://didit.me"
    licenses {
      license {
        name = "MIT"
        url = "https://opensource.org/licenses/MIT"
        distribution = "repo"
      }
    }
    developers {
      developer {
        id = "didit"
        name = "Didit"
        email = "support@didit.me"
        organization = "Didit"
        organizationUrl = "https://didit.me"
      }
    }
    scm {
      url = "https://github.com/didit-protocol/sdk-java"
      connection = "scm:git:https://github.com/didit-protocol/sdk-java.git"
      developerConnection = "scm:git:ssh://git@github.com/didit-protocol/sdk-java.git"
    }
    issueManagement {
      system = "GitHub"
      url = "https://github.com/didit-protocol/sdk-java/issues"
    }
    properties.put(
      "keywords",
      "identity verification, KYC, KYB, AML, liveness, transaction monitoring, Travel Rule, Didit",
    )
  }
}
