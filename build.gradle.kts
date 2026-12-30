plugins {
    java
}

group = "dev.activemaces"
version = "1.0.0"
description = "Scarcity, anti-dupe, combat balance and a complete in-game control panel for Maces."

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://repo.extendedclip.com/releases/")
    maven("https://maven.enginehub.org/repo/")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:1.21.4-R0.1-SNAPSHOT")
    compileOnly("me.clip:placeholderapi:2.11.6")

    // Bundled into the final jar so the plugin has zero mandatory server dependencies.
    implementation("org.xerial:sqlite-jdbc:3.47.1.0") {
        exclude(group = "org.slf4j", module = "slf4j-api")
    }
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(21)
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
            "Built-With" to "Paper API 1.21.4 / Java 21"
        )
    }
}

tasks.build {
    dependsOn(tasks.jar)
}
