plugins {
    kotlin("jvm")
}

dependencies {
    implementation(project(":core-vault"))
    implementation(project(":core-files"))
    implementation(project(":core-search"))

    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}
