plugins {
    id("java")
    id("idea")
}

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

publishing {
    publications {
        create<MavenPublication>("mavenJava") {
            artifactId = base.archivesName.get()
            from(components["java"])
        }
    }
}
