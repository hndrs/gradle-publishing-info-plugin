package io.hndrs.gradle.plugin

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe

internal class LicenseDiscoveryTest : StringSpec({
    "MIT accepts different holders, Markdown headings and line wrapping" {
        val body = licenseText("MIT").substringAfter("\n").trim().replace('\n', ' ')
        KnownLicense.match("\uFEFFMIT License\r\nCopyright © 2025 Example\r\n$body") shouldBe KnownLicense.MIT
    }

    "Apache 2.0 accepts the full text with Windows line endings" {
        KnownLicense.match(licenseText("Apache-2.0").replace("\n", "\r\n")) shouldBe KnownLicense.APACHE_2_0
    }

    "unknown licenses, modified terms and ambiguous declarations are ignored" {
        for (text in listOf(
            "",
            "All rights reserved",
            "SPDX-License-Identifier: LicenseRef-Custom",
            "SPDX-License-Identifier: MIT OR Apache-2.0",
            "SPDX-License-Identifier: MIT\nAdditional conditions",
            licenseText("MIT").replace("without restriction", "with restrictions"),
            licenseText("Apache-2.0") + "\nAdditional terms"
        )) {
            KnownLicense.match(text).shouldBeNull()
        }
    }
})

internal fun licenseText(id: String): String =
    requireNotNull(KnownLicense::class.java.getResource("licenses/$id.txt")).readText()
