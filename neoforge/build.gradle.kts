import org.gradle.api.artifacts.Configuration
import org.gradle.api.artifacts.repositories.MavenArtifactRepository

plugins {
    id("idea")
    id("net.neoforged.moddev") version "2.0.151"
    id("java-library")
}

val MINECRAFT_VERSION: String by rootProject.extra
val PARCHMENT_VERSION: String? by rootProject.extra
val NEOFORGE_VERSION: String by rootProject.extra
val MOD_VERSION: String by rootProject.extra
val SOPHISTICATED_BACKPACKS_VERSION: String by rootProject.extra
val SOPHISTICATED_CORE_VERSION: String by rootProject.extra

base {
    archivesName = "${rootProject.name}-neoforge"
}

repositories {
    maven("https://api.modrinth.com/maven")
    maven("https://neoforged.forgecdn.net/releases/")
}

// ModDevGradle registers NeoForged's Maven repositories itself. Redirect those
// repositories to NeoForged's CDN mirror because maven.neoforged.net is
// unreachable from this network.
repositories.configureEach {
    if (this is MavenArtifactRepository && url.host == "maven.neoforged.net") {
        setUrl(url.toString().replace("https://maven.neoforged.net/", "https://neoforged.forgecdn.net/"))
    }
}

tasks.jar {
    from(rootDir.resolve("LICENSE.txt"))
    manifest {
        attributes["Main-Class"] = "me.loongly.mods.uncraftingtable.desktop.LaunchWarn"
    }
}

neoForge {
    version = NEOFORGE_VERSION

    // Access Transformers (META-INF/accesstransformer.cfg) are auto-detected by ModDevGradle.

    runs {
        create("client") {
            client()
        }
        create("server") {
            server()
            programArgument("--nogui")
        }
    }

    mods {
        create("uncrafting_table") {
            sourceSet(sourceSets.main.get())
        }
    }
}

val localRuntime: Configuration by configurations.creating

configurations {
    runtimeClasspath {
        extendsFrom(localRuntime)
    }
}

dependencies {
    // Common sources are compiled into this module's compileJava task below
    // (source(...) + processResources from(...)), so there is no dependency on the
    // common module's own jar — which also avoids pulling in fabric-loom's Minecraft.

    // Sophisticated Backpacks / Core — optional. Only needed to compile the
    // uncrafting upgrade addon; not bundled and not required at runtime.
    compileOnly("maven.modrinth:sophisticated-core:$SOPHISTICATED_CORE_VERSION")
    compileOnly("maven.modrinth:sophisticated-backpacks:$SOPHISTICATED_BACKPACKS_VERSION")
    localRuntime("maven.modrinth:sophisticated-core:$SOPHISTICATED_CORE_VERSION")
    localRuntime("maven.modrinth:sophisticated-backpacks:$SOPHISTICATED_BACKPACKS_VERSION")
}

tasks.named("compileTestJava").configure {
    enabled = false
}

tasks.test {
    failOnNoDiscoveredTests = false
}

// NeoGradle compiles the game, but we don't want to add our common code to the game's code
val notNeoTask: (Task) -> Boolean = { it: Task -> !it.name.startsWith("neo") && !it.name.startsWith("compileService") }

tasks.withType<JavaCompile>().matching(notNeoTask).configureEach {
    source(project(":common").sourceSets.main.get().allSource)
    source(project(":common").sourceSets.getByName("desktop").allSource)
}

tasks.withType<Javadoc>().matching(notNeoTask).configureEach {
    source(project(":common").sourceSets.main.get().allJava)
    source(project(":common").sourceSets.getByName("desktop").allJava)
}

tasks.withType<ProcessResources>().matching(notNeoTask).configureEach {
    from(project(":common").sourceSets.main.get().resources)
}

java.toolchain.languageVersion = JavaLanguageVersion.of(25)
