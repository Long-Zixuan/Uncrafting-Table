plugins {
    id("java")
}

val MINECRAFT_VERSION by extra { "26.4.1" }
val NEOFORGE_VERSION by extra { "26.4.1.5-beta" }
val FABRIC_LOADER_VERSION by extra { "0.18.5" }
val FABRIC_API_VERSION by extra { "0.144.3+26.1" }

// This value can be set to null to disable Parchment.
val PARCHMENT_VERSION by extra { null }

// https://semver.org/
val MAVEN_GROUP by extra { "me.loongly.mods" }
val ARCHIVE_NAME by extra { "uncrafting_table" }
val MOD_VERSION by extra { "2.0.3" }

// Sophisticated Backpacks / Core — optional (compile-only) dependencies used only by the
// uncrafting upgrade addon. The core Uncrafting Table runs without them.
val SOPHISTICATED_BACKPACKS_VERSION by extra { "26.4.1-3.26.30.2303" }
val SOPHISTICATED_CORE_VERSION by extra { "26.4.1-1.5.50.2548" }

allprojects {
    apply(plugin = "java")
    apply(plugin = "maven-publish")
    group = MAVEN_GROUP
    version = createVersionString()
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
}

subprojects {
    apply(plugin = "maven-publish")

    repositories {
        maven("https://maven.parchmentmc.org/")
        maven("https://api.modrinth.com/maven")
        maven("https://libraries.minecraft.net/")
    }

    base {
        archivesName = "$ARCHIVE_NAME-${project.name}"
    }

    java.toolchain.languageVersion = JavaLanguageVersion.of(25)

    tasks.processResources {
        inputs.property("version", createVersionString())
        filesMatching("META-INF/neoforge.mods.toml") {
            expand(mapOf("version" to createVersionString()))
        }
    }

    version = createVersionString()
    group = "me.loongly.mods"

    tasks.withType<JavaCompile> {
        options.encoding = "UTF-8"
        options.release.set(25)
    }

    tasks.withType<GenerateModuleMetadata>().configureEach {
        enabled = false
    }
}

fun createVersionString(): String {
    val builder = StringBuilder()

    val isReleaseBuild = project.hasProperty("build.release")
    val buildId = System.getenv("GITHUB_RUN_NUMBER")

    if (isReleaseBuild) {
        builder.append(MOD_VERSION)
    } else {
        builder.append(MOD_VERSION.split('-')[0])
        builder.append("-snapshot")
    }

    builder.append("+mc").append(MINECRAFT_VERSION)

    if (!isReleaseBuild) {
        if (buildId != null) {
            builder.append("-build.$buildId")
        } else {
            builder.append("-local")
        }
    }

    return builder.toString()
}
