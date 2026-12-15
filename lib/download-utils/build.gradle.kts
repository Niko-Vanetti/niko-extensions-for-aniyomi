plugins {
    id("lib-android")
}

configurations.configureEach {
    resolutionStrategy.force("com.github.aniyomiorg:extensions-lib:v16")
}
