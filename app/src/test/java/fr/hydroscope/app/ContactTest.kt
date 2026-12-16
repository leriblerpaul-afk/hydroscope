package fr.hydroscope.app

import android.content.Intent
import fr.hydroscope.app.util.Contact
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** « Nous contacter » : la messagerie s'ouvre vers l'adresse de l'éditeur, message prêt à écrire. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ContactTest {
    @Test fun opensMailAppWithAddressSubjectAndFooter() {
        val app = RuntimeEnvironment.getApplication()
        Contact.openMail(app, subject = "HydroScope : mon retour")
        val intent = shadowOf(app).nextStartedActivity
        assertNotNull("Aucune messagerie ouverte", intent)
        assertEquals(Intent.ACTION_SENDTO, intent.action)
        assertTrue(intent.dataString!!.startsWith("mailto:hydroscopedebitsrivieres@gmail.com?subject="))
        assertArrayEquals(arrayOf("hydroscopedebitsrivieres@gmail.com"), intent.getStringArrayExtra(Intent.EXTRA_EMAIL))
        assertEquals("HydroScope : mon retour", intent.getStringExtra(Intent.EXTRA_SUBJECT))
        assertTrue(intent.getStringExtra(Intent.EXTRA_TEXT)!!.contains("HydroScope ${BuildConfig.VERSION_NAME}"))
    }

    @Test fun mailtoEncodesSpecialCharacters() {
        val uri = Contact.mailtoUri("Crue & étiage ?", "a=b\nligne 2")
        val s = uri.toString()
        assertTrue(s, s.startsWith("mailto:hydroscopedebitsrivieres@gmail.com?subject=Crue%20%26%20%C3%A9tiage%20%3F&body="))
        assertTrue(s, s.endsWith("a%3Db%0Aligne%202"))
    }
}
