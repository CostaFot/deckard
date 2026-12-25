plugins {
    id("library.common")
    id("hilt.common")
}

android {
    namespace = "com.costafotiadis.common"
}

dependencies {
    implementation(libs.kotlinx.coroutines.android)
}
