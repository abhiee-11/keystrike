plugins { id("org.jetbrains.kotlin.jvm") }
kotlin { jvmToolchain(25) }
dependencies {
    implementation(project(":language"))
    implementation(project(":typing"))
    implementation(project(":hid"))
    implementation(project(":debugger"))
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    testImplementation(project(":hid-testing"))
}
