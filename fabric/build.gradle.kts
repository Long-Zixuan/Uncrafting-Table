// Fabric loader is reserved for a future implementation. The project structure is
// already in place (common / neoforge / fabric) so a Fabric port can be dropped in
// without restructuring. This module currently only produces an empty stub jar.
plugins {
    id("java")
    id("idea")
    id("net.fabricmc.fabric-loom") version ("1.15.4")
}

val MINECRAFT_VERSION: String by rootProject.extra
val PARCHMENT_VERSION: String? by rootProject.extra
val FABRIC_LOADER_VERSION: String by rootProject.extra
val FABRIC_API_VERSION: String by rootProject.extra
val MOD_VERSION: String by rootProject.extra

base {
    archivesName.set("${rootProject.name}-fabric")
}

dependencies {
    minecraft("com.mojang:minecraft:${MINECRAFT_VERSION}")
    compileOnly("net.fabricmc:fabric-loader:$FABRIC_LOADER_VERSION")
    compileOnly(project(":common"))
}

tasks.test {
    failOnNoDiscoveredTests = false
}

loom {
    runs {
        named("client") {
            client()
            configName = "Fabric Client"
            ideConfigGenerated(true)
            runDir("run")
        }
        named("server") {
            server()
            configName = "Fabric Server"
            ideConfigGenerated(true)
            runDir("run")
        }
    }
}

tasks {
    withType<JavaCompile> {
        source(project(":common").sourceSets.main.get().allSource)
        source(project(":common").sourceSets.getByName("desktop").allSource)
    }

    processResources {
        from(project(":common").sourceSets.main.get().resources)
        inputs.property("version", project.version)
        filesMatching("fabric.mod.json") {
            expand(mapOf("version" to project.version))
        }
    }

    jar {
        from(rootDir.resolve("LICENSE.txt"))
        manifest {
            attributes["Main-Class"] = "me.loongly.mods.uncraftingtable.desktop.LaunchWarn"
        }
    }
}

java.toolchain.languageVersion = JavaLanguageVersion.of(21)
