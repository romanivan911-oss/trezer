buildscript {
    repositories {
        google()
        mavenCentral()
    }
    dependencies {
        classpath("com.android.tools:r8:8.11.18")
    }
}

plugins {
    kotlin("jvm") version "2.4.0" apply false
    kotlin("android") version "2.4.0" apply false
    kotlin("plugin.compose") version "2.4.0" apply false
    id("com.android.application") version "8.10.1" apply false
    id("com.android.library") version "8.10.1" apply false
}
