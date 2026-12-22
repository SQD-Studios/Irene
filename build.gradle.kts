plugins {
    id("shared")

    alias(libs.plugins.shadow)
    alias(libs.plugins.run.paper)
}

repositories {
    maven("https://repo.faststats.dev/releases")
    maven("https://eldonexus.de/repository/maven-public/")
    maven("https://repo.extendedclip.com/releases/")
    maven("https://nexus.scarsz.me/content/groups/public/")
    maven("https://repo.essentialsx.net/releases/")
    mavenCentral()
    maven("https://repo.opencollab.dev/main/")
}

dependencies {
    implementation(project(":api")) {
        exclude("net.chamosmp.sqdlib")
    }
    implementation(libs.sqdlib.paper)
    implementation(libs.faststats.bukkit)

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

java.sourceCompatibility = JavaVersion.VERSION_25


tasks {
    shadowJar {
        configurations = project.configurations.runtimeClasspath.map { setOf(it) }

        relocate("com.sqdstudios.sqdlib", "com.sqdstudios.irene.libs.sqdlib")
        relocate("dev.faststats", "com.sqdstudios.irene.libs.faststats")

        exclude("com/sqdstudios/sqdlib/annotations/**")
        exclude("com/sqdstudios/sqdlib/enums/**")
        exclude("com/sqdstudios/sqdlib/lang/util/**")
        exclude("com/sqdstudios/sqdlib/lang/paper/chamogui/**")
        exclude("com/sqdstudios/sqdlib/lang/paper/econ/**")
        exclude("com/sqdstudios/sqdlib/lang/paper/note/**")
        exclude("com/sqdstudios/sqdlib/lang/paper/plugin/**")
    }

    withType<JavaCompile> {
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