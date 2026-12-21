package com.earstats.app.tracking

import com.earstats.app.R
import com.earstats.app.data.NotificationVisualizerStyle
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

class NotificationVisualizerAvdTest {
    private val styles = mapOf(
        NotificationVisualizerStyle.MOONLIT_TIDE to "moonlit",
        NotificationVisualizerStyle.ETHEREAL_STAFF to "staff",
        NotificationVisualizerStyle.SILK_NOTES to "harp",
        NotificationVisualizerStyle.AURORA_VEIL to "veil"
    )
    private val resources = File("src/main/res")

    private fun xml(path: String): Element {
        val file = resources.resolve(path)
        assertTrue("Missing $file", file.isFile)
        return DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        }.newDocumentBuilder().parse(file).documentElement
    }

    private fun Element.elements(tag: String): List<Element> =
        getElementsByTagName(tag).let { nodes -> List(nodes.length) { nodes.item(it) as Element } }

    private fun Element.android(name: String) =
        getAttributeNS("http://schemas.android.com/apk/res/android", name)

    @Test fun everyStyleAndStateSelectsItsOwnPreboundProgressBar() {
        assertEquals(NotificationVisualizerStyle.entries.toSet(), styles.keys)
        val bars = xml("layout/notification_live_collapsed.xml").elements("ProgressBar")
        assertEquals(8, bars.size)
        val ids = mutableSetOf<Int>()
        for ((style, stem) in styles) {
            for (playing in listOf(false, true)) {
                val suffix = if (playing) "play" else "idle"
                val name = "notif_viz_${stem}_$suffix"
                val id = resolveVisualizerViewId(style, playing)
                assertEquals(name, R.id::class.java.getField(name).getInt(null), id)
                assertTrue(name, id != 0 && ids.add(id))
                val bar = bars.single { it.android("id") == "@+id/$name" }
                assertEquals("@drawable/avd_$name", bar.android("indeterminateDrawable"))
                assertEquals("true", bar.android("indeterminate"))
                assertEquals("gone", bar.android("visibility"))
            }
        }
        assertEquals(8, ids.size)
    }

    @Test fun animatedTargetsExistAndMorphFramesMatchTheirVectorPaths() {
        for (stem in styles.values) {
            for (state in listOf("play", "idle")) {
                val file = "drawable/avd_notif_viz_${stem}_$state.xml"
                val avd = xml(file)
                assertEquals("animated-vector", avd.tagName)
                val vector = avd.elements("vector").single()
                val shapes = vector.elements("path") + vector.elements("group")
                val targets = avd.elements("target")
                assertTrue(file, targets.isNotEmpty())
                for (target in targets) {
                    val name = target.android("name")
                    val context = "$file / $name"
                    val shape = shapes.single { it.android("name") == name }
                    val animator = target.elements("objectAnimator").single()
                    assertEquals(context, "infinite", animator.android("repeatCount"))
                    assertEquals(context, "reverse", animator.android("repeatMode"))
                    val period = 2 * animator.android("duration").toInt()
                    val range = if (state == "play") 2400..4200 else 4800..6400
                    assertTrue(context, period in range)
                    // The pearl follows a motion path and the harp scales groups. Neither morphs.
                    if (shape.tagName == "group") {
                        assertTrue(context, animator.android("propertyName") != "pathData")
                        continue
                    }
                    assertEquals(context, "pathData", animator.android("propertyName"))
                    assertEquals(context, "pathType", animator.android("valueType"))
                    val initial = shape.android("pathData")
                    assertEquals(context, initial, animator.android("valueFrom"))
                    val expected = signature(initial)
                    val frames = animator.elements("keyframe").map { it.android("value") } +
                        animator.android("valueTo")
                    for (frame in frames) assertEquals(context, expected, signature(frame))
                }
            }
        }
    }

    // Compare each command separately. Equal total coordinate counts need not imply morphability.
    private fun signature(path: String): List<Pair<Char, Int>> {
        val commands = Regex("""([a-df-zA-DF-Z])([^a-df-zA-DF-Z]*)""")
        val number = Regex("""[-+]?(?:\d+\.?\d*|\.\d+)(?:[eE][-+]?\d+)?""")
        val arity = mapOf('M' to 2, 'C' to 6, 'Z' to 0)
        assertTrue(path, path.startsWith('M'))
        return commands.findAll(path).map { match ->
            val command = match.groupValues[1].single()
            val args = match.groupValues[2]
            assertTrue(path, number.replace(args, "").all { it.isWhitespace() || it == ',' })
            val count = number.findAll(args).count()
            assertEquals(path, arity.getValue(command), count)
            command to count
        }.toList()
    }
}
