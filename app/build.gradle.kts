plugins {
    kotlin("jvm")
}

dependencies {
    implementation(project(":core-crypto"))
    implementation(project(":core-vault"))
    implementation(project(":core-files"))
    implementation(project(":core-search"))
    implementation(project(":platform-vault"))
    implementation(project(":platform-keyboard"))
    implementation(project(":feature-onboarding"))
    implementation(project(":feature-unlock"))
    implementation(project(":feature-files"))
    implementation(project(":feature-editor"))

    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}
