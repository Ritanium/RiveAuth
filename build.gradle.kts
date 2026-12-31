plugins {
    java
}

allprojects {
    group = providers.gradleProperty("riveauth.group").get()
    version = providers.gradleProperty("riveauth.version").get()
}

subprojects {
    apply(plugin = "java")

    repositories {
        mavenCentral()
        maven("https://repo.papermc.io/repository/maven-public/") {
            name = "papermc"
        }
    }

    java {
        toolchain.languageVersion.set(JavaLanguageVersion.of(providers.gradleProperty("riveauth.java").get().toInt()))
        withSourcesJar()
    }

    tasks.withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        options.release.set(25)
        options.compilerArgs.addAll(listOf("-Xlint:unchecked", "-Xlint:deprecation"))
    }

    tasks.withType<Test>().configureEach {
        useJUnitPlatform()
        jvmArgs("--enable-native-access=ALL-UNNAMED")
        testLogging {
            events("passed", "skipped", "failed")
            exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        }
    }
}

tasks.register("copyPluginJars") {
    dependsOn(":riveauth-velocity:shadowJar", ":riveauth-paper:shadowJar")
    doLast {
        val dest = layout.buildDirectory.dir("libs").get().asFile
        dest.mkdirs()
        copy {
            from(project(":riveauth-velocity").tasks.named("shadowJar"))
            into(dest)
            rename { "RiveAuth-Velocity.jar" }
        }
        copy {
            from(project(":riveauth-paper").tasks.named("shadowJar"))
            into(dest)
            rename { "RiveAuth-Paper.jar" }
        }
    }
}

tasks.register("buildPluginJars") {
    dependsOn("copyPluginJars")
}
