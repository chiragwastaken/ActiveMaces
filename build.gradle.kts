plugins {
    java
}

group = "dev.activemaces"
version = providers.gradleProperty("buildVersion").orElse("1.1.0").get()
description = "Scarcity, anti-dupe, combat balance and a complete in-game control panel for Maces."

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://repo.extendedclip.com/releases/")
    maven("https://maven.enginehub.org/repo/")
}

// Build against the oldest supported Paper API (1.21) so the jar loads on 1.21 through 26.4.x.
// Override with -PpaperApi=... / -PjavaVersion=... to run compile-compatibility checks against newer APIs.
val paperApi = providers.gradleProperty("paperApi").orElse("1.21-R0.1-SNAPSHOT")
val javaVersion = providers.gradleProperty("javaVersion").orElse("21")

dependencies {
    compileOnly("io.papermc.paper:paper-api:${paperApi.get()}")
    compileOnly("me.clip:placeholderapi:2.11.6")

    // Bundled into the final jar so the plugin has zero mandatory server dependencies.
    implementation("org.xerial:sqlite-jdbc:3.47.1.0") {
        exclude(group = "org.slf4j", module = "slf4j-api")
    }
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(javaVersion.get().toInt()))
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(javaVersion.get().toInt())
}

tasks.processResources {
    filesMatching("plugin.yml") {
        expand("version" to project.version)
    }
}

tasks.jar {
    archiveBaseName.set("ActiveMaces")
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE

    // Self-contained fat jar (SQLite JDBC + native drivers). Paper supplies slf4j at runtime.
    from({
        configurations.runtimeClasspath.get().map { dependency ->
            if (dependency.isDirectory) dependency else zipTree(dependency)
        }
    })

    exclude(
        "META-INF/*.SF",
        "META-INF/*.DSA",
        "META-INF/*.RSA",
        "META-INF/MANIFEST.MF",
        "module-info.class"
    )

    manifest {
        attributes(
            "Implementation-Title" to "ActiveMaces",
            "Implementation-Version" to project.version,
            "Built-With" to "Paper API 1.21 baseline / Java 21 (compatible 1.21 – 26.4.x)"
        )
    }
}

tasks.build {
    dependsOn(tasks.jar)
}
