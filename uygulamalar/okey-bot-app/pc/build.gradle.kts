plugins {
    id("org.jetbrains.kotlin.jvm")
    application
}

// Java 17 ve üstünde çalışsın (derleyen JDK ne olursa olsun)
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

// Telefon uygulamasıyla aynı okuma ve karar kodu: Android'e bağlı dosyalar hariç hepsi paylaşılır.
sourceSets["main"].kotlin.srcDir("../app/src/main/java")
sourceSets["main"].kotlin.exclude(
    "**/Ayarlar.kt", "**/BotAccessibilityService.kt", "**/BotService.kt", "**/MainActivity.kt", "**/MetinSablon.kt",
)
sourceSets["main"].resources.srcDir("../app/src/main/assets")

application { mainClass.set("com.okeybot.pc.MainKt") }

tasks.jar {
    manifest { attributes["Main-Class"] = "com.okeybot.pc.MainKt" }
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    from(configurations.runtimeClasspath.get().map { if (it.isDirectory) it else zipTree(it) })
    archiveFileName.set("okey-yardimcisi-pc.jar")
}
