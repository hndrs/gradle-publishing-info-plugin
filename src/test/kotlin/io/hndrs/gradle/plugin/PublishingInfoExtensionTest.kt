package io.hndrs.gradle.plugin

import io.kotest.assertions.assertSoftly
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe

internal class PublishingInfoExtensionTest : StringSpec({
    "publishing metadata is empty and root inheritance is disabled by default" {
        assertSoftly(PublishingInfoExtension()) {
            applyFromRoot shouldBe false
            inceptionYear.shouldBeNull()
            description.shouldBeNull()
            license.shouldBeNull()
            name.shouldBeNull()
            scm.shouldBeNull()
            url.shouldBeNull()
            organization.shouldBeNull()
            developers.shouldBeEmpty()
            contributers.shouldBeEmpty()
        }
    }
})
