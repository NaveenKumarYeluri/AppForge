pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        mavenLocal()
    }
}

rootProject.name = "appforge-patches"

// Composite build: resolves the `dev.appforge:patcher` dependency from the sibling engine project
includeBuild("../appforge-patcher")

