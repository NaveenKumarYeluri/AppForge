plugins {
    id("com.android.application") version "9.5.3" apply false
    // AGP 9 has built-in Kotlin support, so `org.jetbrains.kotlin.android` is not
    // applied. The Compose compiler plugin still comes from Kotlin and pins KGP.
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0" apply false
}
