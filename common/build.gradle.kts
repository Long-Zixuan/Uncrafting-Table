plugins {
    id("java")
    id("idea")
    id("net.fabricmc.fabric-loom") version "1.15.4"
}

val MINECRAFT_VERSION: String by rootProject.extra

// Desktop "double-click the jar" warning launcher (Main-Class), same pattern as
// Sodium Chinese Localization Package.
val desktopSourceSet = sourceSets.create("desktop") {
    java {
        srcDir("src/desktop/java")
    }
}

// This trick hides common tasks in the IDEA list.
tasks.configureEach {
    group = null
}

dependencies {
    minecraft(group = "com.mojang", name = "minecraft", version = MINECRAFT_VERSION)
}

publishing {
    publications {
        create<MavenPublication>("mavenJava") {
            artifactId = base.archivesName.get()
            from(components["java"])
        }
    }
}
