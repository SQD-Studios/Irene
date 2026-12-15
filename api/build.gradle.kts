plugins {
    id("java-library")
}

repositories {
    maven("https://repo.papermc.io/repository/maven-public/")
    maven {
        name = "chamosmpRepoReleases"
        url = uri("https://maven.chamosmp.net/releases")
    }
}

dependencies {
    compileOnly(libs.paper)
    api(libs.sqdlib.paper)
}