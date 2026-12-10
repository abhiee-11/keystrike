plugins { id("org.jetbrains.kotlin.jvm") }
kotlin { jvmToolchain(25) }
dependencies {
    implementation(project(":hid"))
    testImplementation("junit:junit:4.13.2")
}
