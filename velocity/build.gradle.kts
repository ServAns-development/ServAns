plugins {
    java
}

dependencies {
    compileOnly("com.velocitypowered:velocity-api:3.4.0")
    implementation(project(":proxy-common"))
    implementation(project(":discord-common"))
}

tasks.processResources {
    filesMatching("velocity-plugin.json") {
        expand(mapOf("version" to project.version))
    }
}

val fatJar = tasks.register<Jar>("fatJar") {
    group = "build"
    description = "Builds the distributable ServAns Velocity proxy plugin jar"
    archiveBaseName.set("ServAns-Velocity")
    archiveVersion.set(project.version.toString())
    archiveClassifier.set("")
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    manifest {
        attributes(
            "Implementation-Title" to "ServAns-Velocity",
            "Implementation-Version" to project.version.toString()
        )
    }
    from(sourceSets.main.get().output)
    dependsOn(configurations.runtimeClasspath)
    from({
        configurations.runtimeClasspath.get().filter { it.name.endsWith(".jar") }.map { zipTree(it) }
    }) {
        exclude("META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA", "META-INF/MANIFEST.MF")
        exclude("module-info.class", "META-INF/versions/*/module-info.class")
        exclude("org/slf4j/**")
        exclude("META-INF/maven/**")
        // The proxy plugins only use the shared JSON helper and logger; the
        // backend plugin's local database drivers are not needed on a proxy.
        exclude("org/sqlite/**")
        exclude("com/zaxxer/**")
        exclude("org/mariadb/**")
        exclude("META-INF/services/java.sql.Driver")
    }
}

tasks.named<Jar>("jar") {
    enabled = false
}

tasks.named("build") {
    dependsOn(fatJar)
}
