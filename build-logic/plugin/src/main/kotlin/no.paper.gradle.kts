plugins {
    id("java-library")
}

group = "com.sqdstudios.irene"
version = "OB5-1.0.0"
description = "Irene, is a chat plugin, which extends to chat moderation, and linking chats between servers"

java {
    sourceCompatibility = JavaVersion.VERSION_25
    targetCompatibility = JavaVersion.VERSION_25
}

repositories {
    maven("https://maven.chamosmp.net/releases")
    maven("https://repo.papermc.io/repository/maven-public/")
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