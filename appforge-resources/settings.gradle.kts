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

rootProject.name = "appforge-resources"

// Resolve the engine from the sibling project (published to mavenLocal by CI).
includeBuild("../appforge-patcher")
