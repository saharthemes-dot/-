plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
val iconRes = layout.buildDirectory.dir("generated/icon/res").get().asFile
val copyIcon = tasks.register<Copy>("copyIcon") {
    from(rootProject.file("icon.png")) { rename { "ic_launcher.png" } }
    from(rootProject.file("icon.png")) { rename { "ic_launcher_round.png" } }
    into(File(iconRes, "mipmap-xxxhdpi"))
}
tasks.named("preBuild") { dependsOn(copyIcon) }

android {
    sourceSets.getByName("main").res.srcDir(iconRes)
    namespace = "com.mymusic.app"
    compileSdk = 34
    defaultConfig { applicationId = "com.mymusic.app"; minSdk = 26; targetSdk = 34; versionCode = 1; versionName = "1.0" }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
