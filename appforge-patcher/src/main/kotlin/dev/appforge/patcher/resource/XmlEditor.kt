/**
 * # XmlEditor — Structured Android XML Editing
 *
 * This class provides a **DOM-based** API for editing Android XML files — the manifest,
 * layout files, string resources, and so on. Instead of error-prone string manipulation,
 * you work with a parsed [Document] and modify elements, attributes, and text in a
 * type-safe way.
 *
 * ## Why not just use string replace?
 * String replacement breaks when:
 * - The XML has unexpected whitespace or formatting.
 * - Attribute order differs from what you expect.
 * - The same substring appears in multiple places.
 *
 * DOM parsing handles all of these correctly.
 *
 * ## Example: Add INTERNET permission to the manifest
 * ```kotlin
 * val editor = XmlEditor(File("decoded/AndroidManifest.xml"))
 * editor.addPermission("android.permission.INTERNET")
 * editor.save()
 * ```
 *
 * ## Example: Find and modify a layout element
 * ```kotlin
 * val editor = XmlEditor(File("decoded/res/layout/activity_main.xml"))
 * val textView = editor.findElementByAttribute("TextView", "android:id", "@+id/title")
 * if (textView != null) {
 *     editor.setAttribute(textView, "android:text", "Patched Title")
 * }
 * editor.save()
 * ```
 */
package dev.appforge.patcher.resource

import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.w3c.dom.NodeList
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.OutputKeys
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult

/**
 * DOM-based editor for a single Android XML file.
 *
 * The file is parsed into a [Document] in the constructor. You can then query and
 * modify elements using the provided methods, and finally call [save] (or [saveAs])
 * to write the changes back to disk.
 *
 * @param xmlFile The XML file to load and edit.
 * @throws javax.xml.parsers.ParserConfigurationException if the XML parser cannot be created.
 * @throws org.xml.sax.SAXException if the file is not well-formed XML.
 * @throws java.io.IOException if the file cannot be read.
 */
class XmlEditor(private val xmlFile: File) {

    /**
     * The parsed XML document.
     *
     * This is the in-memory representation of the XML file. All modifications
     * (adding elements, changing attributes, etc.) are made here and only written
     * to disk when you call [save] or [saveAs].
     *
     * You can also access this directly for advanced DOM operations not covered
     * by the convenience methods in this class.
     */
    val document: Document

    init {
        require(xmlFile.exists()) {
            "XML file does not exist: ${xmlFile.absolutePath}"
        }

        // Parse the XML file into a DOM Document.
        // DocumentBuilderFactory is Java's built-in XML parser — no external
        // dependencies needed.
        val factory = DocumentBuilderFactory.newInstance().apply {
            // These settings make the parser more lenient and secure:
            isNamespaceAware = true          // needed for android: namespace attributes
            isIgnoringComments = false        // preserve comments in the output
            isIgnoringElementContentWhitespace = false  // preserve formatting
        }

        val builder = factory.newDocumentBuilder()
        document = builder.parse(xmlFile)

        // Normalize the document tree — merges adjacent text nodes and removes
        // empty ones. This makes subsequent queries more predictable.
        document.documentElement.normalize()
    }

    // ── Query methods ─────────────────────────────────────────────────────────

    /**
     * Finds **all** elements in the document with the given [tagName].
     *
     * This searches the **entire** document tree, not just direct children of the root.
     *
     * ### Example
     * ```kotlin
     * // Find all <activity> elements in the manifest
     * val activities = editor.findElementsByTag("activity")
     * activities.forEach { println(it.getAttribute("android:name")) }
     * ```
     *
     * @param tagName The XML tag name to search for (e.g., `"activity"`, `"string"`).
     * @return A list of matching [Element]s. Empty if none found.
     */
    fun findElementsByTag(tagName: String): List<Element> {
        // getElementsByTagName returns a NodeList (a legacy DOM type).
        // We convert it to a Kotlin List<Element> for idiomatic usage.
        val nodeList: NodeList = document.getElementsByTagName(tagName)
        return (0 until nodeList.length)
            .map { nodeList.item(it) }
            .filterIsInstance<Element>()
    }

    /**
     * Finds the **first** element matching [tagName] that has an attribute [attrName]
     * with value [attrValue].
     *
     * This is the workhorse method for locating specific elements — for example,
     * finding a `<string>` element by its `name` attribute, or an `<activity>` by
     * its `android:name`.
     *
     * ### Example
     * ```kotlin
     * // Find <string name="app_name">...</string>
     * val appNameElement = editor.findElementByAttribute("string", "name", "app_name")
     * println(appNameElement?.textContent)  // e.g., "My App"
     * ```
     *
     * @param tagName   The XML tag name (e.g., `"string"`, `"activity"`).
     * @param attrName  The attribute name to match (e.g., `"name"`, `"android:name"`).
     * @param attrValue The expected attribute value.
     * @return The first matching [Element], or `null` if none found.
     */
    fun findElementByAttribute(tagName: String, attrName: String, attrValue: String): Element? {
        return findElementsByTag(tagName).firstOrNull { element ->
            element.getAttribute(attrName) == attrValue
        }
    }

    // ── Mutation methods ──────────────────────────────────────────────────────

    /**
     * Creates a new child element under [parent] with the given [tagName] and
     * optional [attributes].
     *
     * The new element is appended as the **last child** of [parent].
     *
     * ### Example
     * ```kotlin
     * // Add a <meta-data> element inside an <application> element
     * val app = editor.findElementsByTag("application").first()
     * editor.addElement(app, "meta-data", mapOf(
     *     "android:name"  to "com.example.KEY",
     *     "android:value" to "secret123"
     * ))
     * ```
     *
     * @param parent     The parent element to append the new child to.
     * @param tagName    The tag name for the new element.
     * @param attributes A map of attribute name → value pairs to set on the new element.
     *                   Defaults to an empty map (no attributes).
     * @return The newly created [Element], in case you want to add children or text to it.
     */
    fun addElement(
        parent: Element,
        tagName: String,
        attributes: Map<String, String> = emptyMap()
    ): Element {
        // Create the new element within this document's namespace
        val newElement = document.createElement(tagName)

        // Set each attribute on the new element
        for ((name, value) in attributes) {
            newElement.setAttribute(name, value)
        }

        // Append as the last child of the parent
        parent.appendChild(newElement)

        return newElement
    }

    /**
     * Removes [element] from the document.
     *
     * The element and all of its children are removed. If the element has no parent
     * (it's already detached), this method does nothing.
     *
     * ### Example
     * ```kotlin
     * // Remove a specific <uses-permission> element
     * val internetPerm = editor.findElementByAttribute(
     *     "uses-permission", "android:name", "android.permission.INTERNET"
     * )
     * if (internetPerm != null) {
     *     editor.removeElement(internetPerm)
     * }
     * ```
     *
     * @param element The [Element] to remove.
     */
    fun removeElement(element: Element) {
        // parentNode is the DOM node that contains this element.
        // removeChild detaches the element from the tree.
        element.parentNode?.removeChild(element)
    }

    /**
     * Sets (or adds) an attribute on [element].
     *
     * If the attribute already exists, its value is updated. If it doesn't exist,
     * it's added.
     *
     * ### Example
     * ```kotlin
     * // Make the app debuggable
     * val app = editor.findElementsByTag("application").first()
     * editor.setAttribute(app, "android:debuggable", "true")
     * ```
     *
     * @param element The target [Element].
     * @param name    The attribute name (e.g., `"android:debuggable"`).
     * @param value   The attribute value (e.g., `"true"`).
     */
    fun setAttribute(element: Element, name: String, value: String) {
        element.setAttribute(name, value)
    }

    // ── Convenience methods ───────────────────────────────────────────────────

    /**
     * Adds a `<uses-permission>` element to the Android manifest.
     *
     * This is a shortcut for a very common operation. It adds the permission only
     * if it doesn't already exist (to avoid duplicates).
     *
     * ### Example
     * ```kotlin
     * editor.addPermission("android.permission.INTERNET")
     * editor.addPermission("android.permission.ACCESS_NETWORK_STATE")
     * editor.save()
     * ```
     *
     * @param permissionName The full permission name
     *                       (e.g., `"android.permission.INTERNET"`).
     */
    fun addPermission(permissionName: String) {
        // Check if this permission already exists to avoid duplicates.
        // The attribute name in the manifest uses the "android" namespace prefix.
        val existing = findElementByAttribute(
            "uses-permission",
            "android:name",
            permissionName
        )

        if (existing != null) {
            // Permission already declared — nothing to do.
            return
        }

        // Add the <uses-permission> as a child of the root <manifest> element.
        // In a valid AndroidManifest.xml, the root element is always <manifest>.
        val manifest = document.documentElement
        addElement(manifest, "uses-permission", mapOf(
            "android:name" to permissionName
        ))
    }

    // ── Serialisation ─────────────────────────────────────────────────────────

    /**
     * Writes the modified document back to the **original** file.
     *
     * This overwrites the file that was loaded in the constructor. If you want to
     * write to a different file, use [saveAs] instead.
     *
     * ### Example
     * ```kotlin
     * editor.addPermission("android.permission.INTERNET")
     * editor.save()  // writes back to the same file
     * ```
     */
    fun save() {
        saveAs(xmlFile)
    }

    /**
     * Writes the modified document to [outputFile].
     *
     * Parent directories are created automatically if they don't exist.
     *
     * ### Example
     * ```kotlin
     * // Save a modified copy without overwriting the original
     * editor.saveAs(File("output/AndroidManifest.xml"))
     * ```
     *
     * @param outputFile The file to write the XML to.
     */
    fun saveAs(outputFile: File) {
        // Ensure the output directory exists
        outputFile.parentFile?.mkdirs()

        // Use Java's built-in Transformer to serialise the DOM back to XML text.
        val transformer = TransformerFactory.newInstance().newTransformer().apply {
            // Produce nicely indented output so the XML remains human-readable.
            setOutputProperty(OutputKeys.INDENT, "yes")
            setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "4")

            // Preserve the XML declaration (<?xml version="1.0" ...?>)
            setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "no")

            // Use UTF-8 encoding (standard for Android resources)
            setOutputProperty(OutputKeys.ENCODING, "utf-8")
        }

        // DOMSource wraps our in-memory Document; StreamResult directs output to a file.
        val source = DOMSource(document)
        val result = StreamResult(outputFile)

        transformer.transform(source, result)
    }
}
