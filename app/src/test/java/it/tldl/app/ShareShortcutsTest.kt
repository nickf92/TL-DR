package it.tldl.app

import android.content.Context
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ShareShortcutsTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun publishesOneLongLivedSharingShortcut() {
        ShareShortcuts.publish(context)
        ShareShortcuts.publish(context)

        val shortcuts = ShortcutManagerCompat.getDynamicShortcuts(context)
        assertEquals(1, shortcuts.size)
        val shortcut = shortcuts.single()
        assertEquals(ShareShortcuts.SHORTCUT_ID, shortcut.id)
        assertEquals(setOf(ShareShortcuts.CATEGORY), shortcut.categories)
        assertTrue(shortcut.isLongLived)
    }

    @Test
    fun shareTargetCategoryMatchesTheShortcut() {
        val parser = context.resources.getXml(R.xml.shortcuts)
        val categories = mutableListOf<String>()
        while (parser.next() != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
            if (parser.eventType == org.xmlpull.v1.XmlPullParser.START_TAG && parser.name == "category") {
                categories += parser.getAttributeValue("http://schemas.android.com/apk/res/android", "name")
            }
        }
        assertEquals(listOf(ShareShortcuts.CATEGORY), categories)
    }
}
