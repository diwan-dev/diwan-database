plugins {
    id("diwan.java-library")
}

description = "Diwan Database SQLite: the SQLite query and schema grammars and the SQLite engine rules."

dependencies {
    api(project(":core"))
    testImplementation("org.aristonis:diwan-contracts-testing:${property("diwanContractsVersion")}")

    // The tests open real SQLite through the JDBC dialect.
    testImplementation(project(":sqlite-jdbc"))
    testImplementation(testFixtures(project(":core")))
}
