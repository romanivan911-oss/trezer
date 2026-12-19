plugins {
    id("com.android.library")
    kotlin("android")
}

android {
    namespace = "app.aegis.vault.platform.llm"
    compileSdk = 35
    defaultConfig {
        minSdk = 29
        externalNativeBuild {
            cmake {
                cppFlags("-std=c++17", "-O2", "-fvisibility=hidden")
            }
        }
    }
    buildTypes {
        getByName("debug") {
            ndk {
                abiFilters += listOf("arm64-v8a", "x86_64")
            }
        }
        getByName("release") {
            ndk {
                abiFilters += listOf("arm64-v8a")
            }
        }
    }
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
    testOptions { unitTests.all { it.useJUnitPlatform() } }
}

dependencies {
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.20.1")
    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}
