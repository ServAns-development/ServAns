plugins {
    `java-library`
}

dependencies {
    implementation(project(":common"))
    implementation("net.dv8tion:JDA:5.6.1") {
        // Voice is not used, so the native Opus libraries (about 4 MB) can stay out of the jars.
        exclude(group = "club.minnced", module = "opus-java")
    }
    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
    testRuntimeOnly("org.slf4j:slf4j-simple:2.0.16")
}
