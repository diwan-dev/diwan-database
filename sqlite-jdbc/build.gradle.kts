plugins {
    id("diwan.java-library")
}

description = "Diwan Database SQLite on the JVM: the SQLite connector over the xerial JDBC driver, which it brings as a runtime dependency."

dependencies {
    api(project(":sqlite"))

    // The dialect reads xerial's extended result code; only the compile needs the driver.
    compileOnly("org.xerial:sqlite-jdbc:${property("xerialSqliteJdbcVersion")}")

    // A default: the application may override the xerial version or bring its own SQLite JDBC driver.
    runtimeOnly("org.xerial:sqlite-jdbc:${property("xerialSqliteJdbcVersion")}")

    testImplementation("com.zaxxer:HikariCP:5.1.0")
    testImplementation(testFixtures(project(":core")))
}
