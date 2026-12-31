pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
        maven("https://repo.papermc.io/repository/maven-public/") {
            name = "papermc"
        }
    }
}

rootProject.name = "RiveAuth"

include("riveauth-common")
include("riveauth-velocity")
include("riveauth-paper")
