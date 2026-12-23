pluginManagement {
    includeBuild("build-logic")
}

rootProject.name = "diwan-database"

include("core", "sqlite", "sqlite-jdbc", "pgsql", "eloquent", "testing")

// The Android driver compiles against android.jar from an Android SDK; without one it is left out.
val androidSdk = System.getenv("ANDROID_HOME") ?: System.getenv("ANDROID_SDK_ROOT")
if (androidSdk != null && file("$androidSdk/platforms").isDirectory) {
    include("android")
} else {
    logger.lifecycle("Android SDK not found (ANDROID_HOME); the android module is not built")
}

// The contracts library is built from its local source (branch v0.4) until contracts 0.4.0 is on
// Maven Central. Both modules are substituted by name, because Gradle does not match the contracts
// projects to their modules on its own.
includeBuild("../../ContractProject/code") {
    name = "diwan-contracts"
    dependencySubstitution {
        substitute(module("org.aristonis:diwan-contracts")).using(project(":"))
        substitute(module("org.aristonis:diwan-contracts-testing")).using(project(":testing"))
    }
}

// The collections library is built from its local source (branch v0.2) until collections 0.2.0 is
// on Maven Central. To switch to Maven, delete both includeBuild blocks together; the versions in
// gradle.properties then apply. Run ./gradlew :core:dependencyInsight --dependency diwan-contracts
// to confirm it.
includeBuild("../../CollectionProject/code") {
    name = "diwan-collections"
    dependencySubstitution {
        substitute(module("org.aristonis:diwan-collections")).using(project(":"))
    }
}
