plugins {
    kotlin("jvm")
}

dependencies {
    implementation(project(":core-crypto"))
    implementation(project(":core-vault"))
    implementation("org.bouncycastle:bcprov-jdk18on:1.78.1")

    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}
