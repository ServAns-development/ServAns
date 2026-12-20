plugins {
    `java-library`
}

dependencies {
    api(project(":common"))
    implementation("org.yaml:snakeyaml:2.2")
}
