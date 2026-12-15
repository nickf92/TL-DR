package it.tldl.app

import android.content.Context
import android.graphics.Bitmap
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ShareShortcutsTest {

    private val context: Context = RuntimeEnvironment.getApplication()
    // Unit tests don't load the app's res/: a plain bitmap stands in for the launcher icon.
    private val icon = IconCompat.createWithBitmap(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888))

    @Test
    fun publishesOneSharingShortcut() {
        ShareShortcuts.publish(context, icon)
        ShareShortcuts.publish(context, icon)

        val shortcuts = ShortcutManagerCompat.getDynamicShortcuts(context)
        assertEquals(1, shortcuts.size)
        val shortcut = shortcuts.single()
        assertEquals(ShareShortcuts.SHORTCUT_ID, shortcut.id)
        assertEquals(setOf(ShareShortcuts.CATEGORY), shortcut.categories)
    }

    @Test
    fun shareTargetMatchesTheShortcut() {
        // Gradle runs unit tests from the module folder.
        val xml = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            .newDocumentBuilder().parse(File("src/main/res/xml/shortcuts.xml"))
        val ns = "http://schemas.android.com/apk/res/android"
        val target = xml.getElementsByTagName("share-target").item(0) as org.w3c.dom.Element
        val category = target.getElementsByTagName("category").item(0) as org.w3c.dom.Element
        val data = target.getElementsByTagName("data").item(0) as org.w3c.dom.Element

        assertEquals(TransparentShareActivity::class.java.name, target.getAttributeNS(ns, "targetClass"))
        assertEquals(ShareShortcuts.CATEGORY, category.getAttributeNS(ns, "name"))
        assertEquals("audio/*", data.getAttributeNS(ns, "mimeType"))
    }
}
