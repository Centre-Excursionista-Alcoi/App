package org.centrexcursionistalcoi.app.ui.icons

import com.mohamedrejeb.calf.cupertino.icons.CupertinoIcons
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.centrexcursionistalcoi.app.ui.icons.materialsymbols.Close
import org.centrexcursionistalcoi.app.ui.icons.materialsymbols.Hiking
import org.centrexcursionistalcoi.app.ui.icons.materialsymbols.MaterialSymbols

class TestCupertinoIconMapping {
    @Test
    fun `no two mapped icons share a name`() {
        // The lookup is by vector name: a collision would silently drop one of the mappings
        assertEquals(cupertinoIconMappings.size, CupertinoIconCodes.size)
    }

    @Test
    fun `mapped icons resolve to their glyph, others to none`() {
        assertEquals(CupertinoIcons.xmark, CupertinoIconCodes[MaterialSymbols.Close.name])
        // Domain icons have no Cupertino counterpart, and keep being drawn as vectors on iOS
        assertNull(CupertinoIconCodes[MaterialSymbols.Hiking.name])
    }
}
