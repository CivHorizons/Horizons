import dev.detekt.gradle.Detekt

plugins {
    kotlin("jvm") version "2.3.0"
    id("java-library")
    id("idea")
    id("maven-publish")
    id("com.gradleup.shadow") version "9.3.1"
    id("dev.detekt") version "2.0.0-alpha.8"

    id("com.azuredoom.hytale-tools") version "1.0.54"

    id("net.civhorizons.puppet") version "0.1.0-SNAPSHOT"
}

group = findProperty("pluginGroup") as String
version = findProperty("pluginVersion") as String

repositories {
    mavenLocal()
    mavenCentral()
    maven("https://maven.pkg.github.com/civhorizons/puppet") {
        name = "GitHubPackages"
        credentials(PasswordCredentials::class)
    }
}

dependencies {
    implementation("org.postgresql:postgresql:42.7.15")
    implementation("com.zaxxer:HikariCP:7.1.0")
    implementation("org.flywaydb:flyway-core:13.15.0")
    implementation("org.flywaydb:flyway-database-postgresql:13.15.0")
    implementation("io.prometheus:prometheus-metrics-core:1.10.0")
    implementation("io.prometheus:prometheus-metrics-exporter-httpserver:1.10.0")
    implementation("io.prometheus:prometheus-metrics-instrumentation-jvm:1.10.0")

    testImplementation(kotlin("test"))
    testImplementation(platform("org.junit:junit-bom:5.11.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation("org.testcontainers:testcontainers-postgresql:2.0.5")
}

// The Hytale server jar is provided by hytale-tools on the main compile classpath only.
// Tests exercise codecs and model classes, so they need it at compile and run time too.
sourceSets.test {
    compileClasspath += sourceSets.main.get().compileClasspath
    runtimeClasspath += sourceSets.main.get().compileClasspath
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(25))
    }
}

hytaleTools {
    javaVersion = 25
    hytaleVersion = "0.8.3"
    patchline = "release"

    manifestGroup = "CivHorizons"
    modId = "Horizons"
    mainClass = "net.civhorizons.horizons.Horizons"
    modCredits = "SoundTech"
    includesPack = true
    assetPackRunDirectory = layout.projectDirectory.dir("run/mods/CivHorizons_Horizons_Assets")

    manifestDependencies = ""
    // Loaded first when present, so the welcome book item can build on its book template
    manifestOptionalDependencies = "Conczin:Books and Papers=^1.2.4"

    bundleAssetEditorRuntime = false
    disableCurseMaven = true
    disableModtaleResolver = true
    disableModifoldRepo = true
    disablePlaceholderApiMaven = true
    disableHytaleModsInfoMaven = true
    disableHytaleModdingMaven = true
    disableAzureDoomMaven = true
}

configurations.named("hytaleBundledRuntime") { withDependencies { clear() } }

puppet {
    catalog = "net.civhorizons.horizons.HorizonsScenarios"
}

tasks {
    jar {
        archiveClassifier.set("plain")
    }

    shadowJar {
        archiveBaseName.set(rootProject.name)
        archiveClassifier.set("")
        duplicatesStrategy = DuplicatesStrategy.INCLUDE
        mergeServiceFiles()
        val libs = "net.civhorizons.horizons.libs"
        relocate("org.postgresql", "$libs.postgresql")
        relocate("com.zaxxer.hikari", "$libs.hikari")
        relocate("org.flywaydb", "$libs.flywaydb")
        relocate("io.prometheus", "$libs.prometheus")
    }

    build {
        dependsOn(shadowJar)
    }
}

publishing {
    publications {
        create<MavenPublication>("plugin") {
            artifactId = "horizons"
            version = findProperty("publishVersion") as String? ?: project.version.toString()
            artifact(tasks.shadowJar)
        }
    }
    repositories {
        maven("https://maven.pkg.github.com/civhorizons/horizons") {
            name = "GitHubPackages"
            credentials(PasswordCredentials::class)
        }
    }
}

tasks.test {
    useJUnitPlatform {
        excludeTags("integration")
    }
}

val integrationTest = tasks.register<Test>("integrationTest") {
    // HytaleLogger refuses to load without it
    systemProperty("java.util.logging.manager", "com.hypixel.hytale.logger.backend.HytaleLogManager")
    group = "verification"
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath

    useJUnitPlatform {
        includeTags("integration")
    }
    shouldRunAfter(tasks.test)
}

tasks.check {
    dependsOn(integrationTest)
}

detekt {
    buildUponDefaultConfig = true
    config.setFrom(file("config/detekt/detekt.yml"))
}

tasks.named<Detekt>("detekt") {
    source(file("src/scenario/kotlin"))
}

tasks.withType<Detekt>().configureEach {
    reports {
        html.required = true

    }
}
