plugins {
    id("com.android.asset-pack")
}

assetPack {
    packName.set("modelassets")
    dynamicDelivery {
        deliveryType.set("install-time")
    }
}

android {
    sourceSets.getByName("main").assets.srcDirs(
        project(":app").layout.buildDirectory.dir("generated/wakeWordAssets"),
        project(":app").layout.buildDirectory.dir("generated/bundledAsrAssets"),
        project(":app").layout.buildDirectory.dir("generated/bundledTtsAssets"),
        project(":app").layout.buildDirectory.dir("generated/bundledEnglishTtsAssets"),
        project(":app").layout.buildDirectory.dir("generated/bundledLocalBrainAssets")
    )
}

tasks.named("preBuild").configure {
    dependsOn(
        ":app:prepareBundledWakeWordModel",
        ":app:prepareBundledAsrModel",
        ":app:prepareBundledTtsModel",
        ":app:prepareBundledEnglishTtsModel",
        ":app:prepareBundledLocalBrainModel"
    )
}
