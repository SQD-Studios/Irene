plugins {
    id("java")
    id("maven-publish")

    alias(libs.plugins.shadow)
    alias(libs.plugins.run.paper)
}

repositories {
    maven {
        url = uri("https://repo.papermc.io/repository/maven-public/")
    }
    maven {
        name = "chamosmpRepoReleases"
        url = uri("https://maven.chamosmp.net/releases")
    }
    maven("https://eldonexus.de/repository/maven-public/")
    maven("https://repo.extendedclip.com/releases/")
    maven("https://nexus.scarsz.me/content/groups/public/")
    maven("https://repo.essentialsx.net/releases/")
    mavenCentral()
    maven("https://repo.opencollab.dev/main/")
}

dependencies {
    compileOnly(libs.paper)

    implementation(project(":api")) {
        exclude("net.chamosmp.sqdlib")
    }
    implementation(libs.sqdlib.paper)
    implementation(libs.bstats.bukkit)

    // StrokkCommands
    compileOnly(libs.strokk.paper)
    annotationProcessor(libs.strokk.paper.proccesor)

    // Plugin Dependencies
    compileOnly(libs.luckperms)
    compileOnly(libs.placeholderapi)

    // Geyser Chat / Chat reporting
    compileOnly(libs.floodgate)
    compileOnly(libs.packetevents)

    // Discord Integration
    compileOnly(libs.discordsrv)
    compileOnly(libs.essx) { exclude("*") }
    compileOnly(libs.essx.discord) { exclude("*") }

    // Plugin Messaging
    compileOnly(libs.lettuce)
    compileOnly(libs.jnats) { exclude("*") }
    compileOnly(libs.rabbitmq)
}

group = "com.sqdstudios.irene"
version = "OB4-1.0.0"
description = "Irene, is a chat plugin, which extends to chat moderation, and linking chats between servers"
java.sourceCompatibility = JavaVersion.VERSION_25


tasks {
    shadowJar {
        configurations = project.configurations.runtimeClasspath.map { setOf(it) }

        relocate("net.chamosmp.sqdlib", "net.chamosmp.irene.libs.sqdlib")
        relocate("org.bstats", "net.chamosmp.irene.libs.bstats")
    }

    withType<JavaCompile> {
        options.encoding = "UTF-8"
    }
    withType<Javadoc> {
        options.encoding = "UTF-8"
    }

    processResources {
        val props = mapOf("version" to project.version, "description" to project.description)
        inputs.properties(props)
        filteringCharset = "UTF-8"

        filesMatching("paper-plugin.yml") {
            expand(props)
        }
    }

    runServer {
        downloadPlugins {
            modrinth("lKEzGugV", "2.12.3") // PlaceholderAPI
            modrinth("Vebnzrzj", "v5.5.95-bukkit") // LuckPerms
            modrinth("HYKaKraK", "2.15.1+spigot") // Packetevents
            //modrinth("UmLGoGij", "1.30.5") // DiscordSRV
        }
        minecraftVersion("26.3")
        disablePluginRemapping()
        args("--port", "25565")
        systemProperty("com.mojang.eula.agree", true)
        systemProperty("disable.watchdog", false)
        jvmArgs(
            "-Xms16384M",
            "-Xmx16384M",
            "-XX:+AlwaysPreTouch",
            "-XX:+DisableExplicitGC",
            "-XX:+PerfDisableSharedMem",
            "-XX:+UnlockExperimentalVMOptions",
            "-XX:+UseG1GC",
            "-XX:G1HeapRegionSize=8M",
            "-XX:G1MaxNewSizePercent=40",
            "-XX:G1MixedGCCountTarget=4",
            "-XX:G1MixedGCLiveThresholdPercent=90",
            "-XX:G1NewSizePercent=30",
            "-XX:G1RSetUpdatingPauseTimePercent=5",
            "-XX:G1ReservePercent=20",
            "-XX:InitiatingHeapOccupancyPercent=15",
            "-XX:MaxTenuringThreshold=1",
            "-XX:SurvivorRatio=32",
            "-XX:+UseCompactObjectHeaders",
            "-Dusing.aikars.flags=https://mcflags.emc.gs",
            "-Daikars.new.flags=true"
        )
    }
    runPaper.folia.registerTask {
        downloadPlugins {
            modrinth("Vebnzrzj", "v5.5.95-bukkit") // LuckPerms
            modrinth("HYKaKraK", "2.15.1+spigot") // Packetevents
            modrinth("lKEzGugV", "2.12.3") // PlaceholderAPI
        }
        runDirectory(file("run-folia"))
        args("--port", "25564")
        systemProperty("com.mojang.eula.agree", true)
        systemProperty("disable.watchdog", false)
    }
}