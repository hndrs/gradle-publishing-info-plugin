package io.hndrs.gradle.plugin

import org.w3c.dom.Document
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.xpath.XPathFactory

internal fun File.pom(publication: String): Document =
    resolve("build/publications/$publication/pom-default.xml").readPom()

internal fun File.readPom(): Document =
    DocumentBuilderFactory.newInstance().apply {
        setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
    }.newDocumentBuilder().parse(this)

internal fun Document.value(expression: String): String =
    XPathFactory.newInstance().newXPath().evaluate(expression, documentElement)
