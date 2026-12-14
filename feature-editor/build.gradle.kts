plugins {
    kotlin("jvm")
}

dependencies {
    implementation(project(":core-vault"))
    implementation(project(":core-files"))

    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}
