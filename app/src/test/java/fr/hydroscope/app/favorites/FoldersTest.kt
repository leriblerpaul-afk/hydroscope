package fr.hydroscope.app.favorites

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FoldersTest {
    @Test fun createMoveRenameDelete() {
        var f = Folders().create("Doubs").create(" doubs ").create("Loue")
        assertEquals(listOf("Doubs", "Loue"), f.names)
        f = f.move("s:A", "Loue").move("s:B", "Inconnu")
        assertEquals("Loue", f.folderOf("s:A"))
        assertNull(f.folderOf("s:B"))
        f = f.rename("Loue", "Haute Loue")
        assertEquals("Haute Loue", f.folderOf("s:A"))
        f = f.delete("Haute Loue")
        assertNull(f.folderOf("s:A"))
        assertEquals(listOf("Doubs"), f.names)
    }
}
