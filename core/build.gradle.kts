plugins {
    id("diwan.java-library")
    `java-test-fixtures`
}

description = "Diwan Database core: connections and transactions, the JDBC adapter, the query and schema builders, and migrations."

dependencies {
    // An api dependency, because collection types appear in core's public signatures (Rows,
    // QueryCursor, pluck). The version lives in gradle.properties.
    api("org.aristonis:diwan-collections:${property("diwanCollectionsVersion")}")

    // An api dependency, because contract types (Arrayable) appear in core's public signatures (Row).
    // The version lives in gradle.properties.
    api("org.aristonis:diwan-contracts:${property("diwanContractsVersion")}")

    // The shipped-codes pin check of every error-code enum.
    testImplementation("org.aristonis:diwan-contracts-testing:${property("diwanContractsVersion")}")

    // Migrator behaviour is tested against real SQLite DDL; core's main code never sees the module.
    testImplementation(project(":sqlite"))
    testImplementation(project(":sqlite-jdbc"))
}

// Test helpers never ship. The publish plugin adds the fixture sources variant only after
// evaluation, so the skips run then.
afterEvaluate {
    val javaComponent = components["java"] as AdhocComponentWithVariants
    listOf("testFixturesApiElements", "testFixturesRuntimeElements", "testFixturesSourcesElements").forEach {
        javaComponent.withVariantsFromConfiguration(configurations[it]) { skip() }
    }
}
