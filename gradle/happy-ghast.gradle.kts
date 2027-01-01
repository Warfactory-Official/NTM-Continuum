val sharedSources = rootProject.file("src/happyghast/java")

fun adapted() = tasks.register<Sync>("prepareHappyGhast") {
    from(sharedSources)
    into(layout.buildDirectory.dir("generated/happyghast"))
    filter { it.replace("renderer.state.level.CameraRenderState", "renderer.state.CameraRenderState")
            .replace("interact(Player player, InteractionHand hand, Vec3 location)", "interact(Player player, InteractionHand hand)")
            .replace("super.interact(player, hand, location)", "super.interact(player, hand)")
            .replace("bomb.interact(player, InteractionHand.MAIN_HAND, bomb.position())", "bomb.interact(player, InteractionHand.MAIN_HAND)")
    }
}

// Only 1.21.11 compiles a rewritten copy, so IDE edits elsewhere land in the real sources.
the<SourceSetContainer>()["main"].java.srcDir(if (project.name.startsWith("1.21.11-")) adapted() else sharedSources)
