plugins {
    id("diwan.java-library")
}

description = "Diwan Database Testing: a JUnit 5 extension that resets the database between tests, and database assertions."

// Gradle knows a project by group and name. Without its own group this module and the contracts
// testing module are both org.aristonis:testing, and a source build of contracts resolves to this
// module. The published coordinates do not change.
group = "org.aristonis.database"

dependencies {
    api(project(":core"))
    // The extension and the assertions need JUnit and, for model assertions, the eloquent module only
    // when the application already uses them; neither is forced on a consumer.
    compileOnly(platform("org.junit:junit-bom:6.1.3"))
    compileOnly("org.junit.jupiter:junit-jupiter-api")
    compileOnly(project(":eloquent"))

    testImplementation("org.aristonis:diwan-contracts-testing:${property("diwanContractsVersion")}")
    testImplementation(project(":sqlite"))
    testImplementation(project(":sqlite-jdbc"))
    testImplementation(project(":pgsql"))
    testImplementation(testFixtures(project(":pgsql")))
    testImplementation(testFixtures(project(":core")))
    testImplementation(project(":eloquent"))
    testImplementation("org.postgresql:postgresql:42.7.14")
    // Runs fixture test classes through the engine, to check behavior that spans test classes.
    testImplementation("org.junit.platform:junit-platform-testkit")
}
