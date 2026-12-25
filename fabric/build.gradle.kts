// Fabric loader is reserved for a future implementation. The project structure is
// already in place (common / neoforge / fabric) so a Fabric port can be dropped in
// without restructuring. This module currently only produces an empty stub jar.
plugins {
    id("java")
    id("idea")
}

base {
    archivesName.set("${rootProject.name}-fabric")
}

dependencies {
    compileOnly(project(":common"))
}

tasks.test {
    failOnNoDiscoveredTests = false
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

java.toolchain.languageVersion = JavaLanguageVersion.of(25)
