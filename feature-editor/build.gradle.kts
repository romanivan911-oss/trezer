plugins {
    kotlin("jvm")
}

dependencies {
    implementation(project(":core-vault"))
    implementation(project(":core-files"))

    testImplementation(project(":core-crypto"))
    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}
