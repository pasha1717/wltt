plugins {
    id("org.jetbrains.kotlin.jvm")
    application
}

kotlin { jvmToolchain(17) }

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
