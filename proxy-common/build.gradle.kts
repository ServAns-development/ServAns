plugins {
    `java-library`
}

dependencies {
    api(project(":common"))
    implementation("org.yaml:snakeyaml:2.2")
    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
}
