package com.roomplannerar.backend.feature.launch

import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

@EmptyCatalog
class LaunchEmptyCatalogIT : LaunchApiTestBase() {
    @Test
    fun `app-launch - Launch data parts are validated independently - valid empty catalog is published as success`() {
        val models = get("/api/v1/catalog/models")
        val menu = get("/api/v1/catalog/menu")

        models.statusCode.value() shouldBe 200
        json(models)["models"] shouldHaveSize 0
        menu.statusCode.value() shouldBe 200
        json(menu)["rooms"] shouldHaveSize 0
        json(menu)["categories"] shouldHaveSize 0
        assertContract("/api/v1/catalog/models", models)
        assertContract("/api/v1/catalog/menu", menu)
    }

    @Test
    fun `app-launch - Launch data parts are validated independently - empty tags and guide are valid too`() {
        json(get("/api/v1/catalog/tags"))["tags"] shouldHaveSize 0
        json(get("/api/v1/guide"))["topics"] shouldHaveSize 0
        PATHS.values.forEach { assertContract(it, get(it)) }
    }

    @Test
    fun `app-launch - Forced update blocks the app - missing client entries stay absent`() {
        val clients = json(get("/api/v1/client-config"))["clients"]

        clients["androidNative"]["minVersion"].asText() shouldBe "3.0.0"
        clients.has("flutterIos") shouldBe false
        clients.has("flutterAndroid") shouldBe false
    }
}
