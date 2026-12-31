plugins {
    `java-library`
}

dependencies {
    compileOnly("net.kyori:adventure-api:5.2.0")
    compileOnly("net.kyori:adventure-text-minimessage:5.2.0")
    compileOnly("net.kyori:adventure-text-serializer-plain:5.2.0")
    testImplementation("net.kyori:adventure-api:5.2.0")
    testImplementation("net.kyori:adventure-text-minimessage:5.2.0")
    testImplementation("net.kyori:adventure-text-serializer-plain:5.2.0")

    implementation("org.yaml:snakeyaml:2.7")
    implementation("com.zaxxer:HikariCP:7.1.0")
    implementation("org.slf4j:slf4j-api:2.0.20")
    implementation("org.slf4j:slf4j-nop:2.0.20")
    implementation("org.xerial:sqlite-jdbc:3.55.0.0")
    implementation("com.mysql:mysql-connector-j:26.10.0")
    implementation("org.mariadb.jdbc:mariadb-java-client:4.0.0")
    implementation("org.bouncycastle:bcprov-jdk18on:1.87")

    testImplementation("org.junit.jupiter:junit-jupiter:6.1.3")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.jar {
    archiveBaseName.set("riveauth-common")
}
