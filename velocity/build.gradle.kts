plugins {
    id("no.paper")

    alias(libs.plugins.shadow)
}

repositories {
    maven("https://repo.faststats.dev/releases")
}

dependencies {
    compileOnly(libs.velocity.api)

    implementation(libs.faststats.velocity)
}

tasks {
    shadowJar {
        configurations = project.configurations.runtimeClasspath.map { setOf(it) }

        relocate("dev.faststats", "com.sqdstudios.irene.libs.faststats")
    }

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