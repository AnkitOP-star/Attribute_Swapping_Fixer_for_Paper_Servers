plugins { java }

group = "com.wildera"
version = "1.0.0"

java { toolchain { languageVersion.set(JavaLanguageVersion.of(25)) } }

repositories {
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:26.1.2.build.+")
}

tasks.jar { archiveFileName.set("AttributeSwap.jar") }
