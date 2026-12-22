plugins {
    id("no.paper")
}

dependencies {
    compileOnly(libs.velocity.api)
}

tasks {
    withType<JavaCompile> {
        options.encoding = "UTF-8"
    }

    processResources {
        val props = mapOf("version" to project.version, "description" to project.description)
        inputs.properties(props)
        filteringCharset = "UTF-8"

        filesMatching("velocity-plugin.json") {
            expand(props)
        }
    }
}