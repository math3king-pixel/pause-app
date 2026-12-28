plugins { id("com.android.application") }

android {
    namespace = "com.jamkkanman.app"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig {
        applicationId = "com.jamkkanman.app"
        minSdk = 26
        targetSdk = 37
        versionCode = 3
        versionName = "0.3"
    }
    buildTypes {
        // 스토어에 올리기 전까지는 이 PC의 디버그 키로 서명해 폰에 직접 깐다.
        release { signingConfig = signingConfigs.getByName("debug") }
    }
}

// 화면은 저장소 맨 위의 웹앱을 그대로 넣는다.
abstract class CopyWeb : DefaultTask() {
    @get:InputFiles @get:PathSensitive(PathSensitivity.NAME_ONLY) abstract val files: ConfigurableFileCollection
    @get:InputDirectory @get:PathSensitive(PathSensitivity.NAME_ONLY) abstract val fonts: DirectoryProperty
    @get:OutputDirectory abstract val out: DirectoryProperty
    @get:Inject abstract val fs: FileSystemOperations
    @TaskAction fun run() { fs.sync { into(out.dir("web")); from(files); from(fonts) { into("fonts") } } }
}
val copyWeb = tasks.register<CopyWeb>("copyWeb") {
    files.from(listOf("index.html", "style.css", "logic.js", "db.js", "art.js", "app.js", "manifest.webmanifest", "icon-192.png", "icon-512.png").map { rootProject.file("../$it") })
    fonts = rootProject.layout.projectDirectory.dir("../fonts")
}
androidComponents.onVariants { it.sources.assets?.addGeneratedSourceDirectory(copyWeb, CopyWeb::out) }

dependencies {
    implementation("androidx.activity:activity:1.13.1")
    implementation("androidx.webkit:webkit:1.15.0")
    testImplementation("junit:junit:4.13.2")
}
