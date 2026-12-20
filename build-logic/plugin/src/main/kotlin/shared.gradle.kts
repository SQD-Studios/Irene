plugins {
    id("java-library")
}

group = "com.sqdstudios.irene"
version = "OB4-1.0.0"
description = "Irene, is a chat plugin, which extends to chat moderation, and linking chats between servers"

java {
    sourceCompatibility = JavaVersion.VERSION_25
    targetCompatibility = JavaVersion.VERSION_25
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:26.3.build.+")
}

repositories {
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://maven.chamosmp.net/releases")
    maven("https://eldonexus.de/repository/maven-public/")
    maven("https://repo.extendedclip.com/releases/")
    maven("https://nexus.scarsz.me/content/groups/public/")
    maven("https://repo.essentialsx.net/releases/")
    mavenCentral()
    maven("https://repo.opencollab.dev/main/")
}

tasks {
    withType<JavaCompile> {
        options.encoding = "UTF-8"
    }
    withType<Javadoc> {
        options.encoding = "UTF-8"
        options {
            this as StandardJavadocDocletOptions
            tags("apiNote:a:API Note:")
        }
    }
}