import org.gradle.api.tasks.Sync

plugins {
    id("com.android.asset-pack")
}

assetPack {
    packName.set("modelassets")
    dynamicDelivery {
        deliveryType.set("install-time")
    }
}

val generatedModelAssetRoots = listOf(
    "generated/wakeWordAssets",
    "generated/bundledAsrAssets",
    "generated/bundledTtsAssets",
    "generated/bundledEnglishTtsAssets",
    "generated/bundledLocalBrainAssets"
)

val modelPreparationTasks = listOf(
    ":app:prepareBundledWakeWordModel",
    ":app:prepareBundledAsrModel",
    ":app:prepareBundledTtsModel",
    ":app:prepareBundledEnglishTtsModel",
    ":app:prepareBundledLocalBrainModel"
)

val syncGeneratedModelAssets by tasks.registering(Sync::class) {
    dependsOn(modelPreparationTasks)
    generatedModelAssetRoots.forEach { root ->
        from(project(":app").layout.buildDirectory.dir(root))
    }
    into(layout.projectDirectory.dir("src/main/assets"))
}

// Asset-pack projects do not expose the application plugin preBuild task.
// Wire generated assets into the asset-pack merge/package tasks instead.
tasks.configureEach {
    if (name.startsWith("merge") || name.startsWith("package")) {
        dependsOn(syncGeneratedModelAssets)
    }
}
