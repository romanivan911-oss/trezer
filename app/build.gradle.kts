plugins {
    id("com.android.application")
    kotlin("android")
    kotlin("plugin.compose")
}

android {
    namespace = "app.aegis.vault"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.aegis.vault"
        minSdk = 29
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    testOptions {
        unitTests.all {
            it.useJUnitPlatform()
        }
    }
}

dependencies {
    implementation(project(":core-crypto"))
    implementation(project(":core-vault"))
    implementation(project(":core-files"))
    implementation(project(":core-search"))
    implementation(project(":platform-vault"))
    implementation(project(":platform-keyboard"))
    implementation(project(":platform-llm"))
    implementation(project(":platform-audio"))
    implementation(project(":feature-onboarding"))
    implementation(project(":feature-unlock"))
    implementation(project(":feature-files"))
    implementation(project(":feature-editor"))

    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")

    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
