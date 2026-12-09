package com.example

import com.example.domain.nlu.FrenchDimensionInterpreter
import com.example.domain.nlu.FrenchFormatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FrenchDimensionInterpreterTest {

    @Test
    fun `acceptance 1 - la piece a une hauteur de 2,5 metres`() {
        val result = FrenchDimensionInterpreter.interpret("La pièce à une hauteur de 2,5 mètres")
        assertTrue(result.understood)
        assertEquals(2.5, result.hauteurMeters!!, 0.001)
        assertNull(result.largeurMeters)
        assertNull(result.longueurMeters)
        assertTrue(result.confirmationSpeechFr.contains("hauteur", ignoreCase = true))
    }

    @Test
    fun `acceptance 2 - hauteur de 2,5 metres`() {
        val result = FrenchDimensionInterpreter.interpret("Hauteur de 2,5 mètres")
        assertTrue(result.understood)
        assertEquals(2.5, result.hauteurMeters!!, 0.001)
        assertNull(result.largeurMeters)
        assertNull(result.longueurMeters)
    }

    @Test
    fun `acceptance 3 - hauteur 2,5 metres et longeur typo 4 metres`() {
        val result = FrenchDimensionInterpreter.interpret("Hauteur de 2,5 mètres, Longeur 4 mètres")
        assertTrue(result.understood)
        assertEquals(2.5, result.hauteurMeters!!, 0.001)
        assertEquals(4.0, result.longueurMeters!!, 0.001)
        assertNull(result.largeurMeters)
    }

    @Test
    fun `acceptance 4 - largeur 312 centi-metres converts to 3,12 meters`() {
        val result = FrenchDimensionInterpreter.interpret("Largeur 312 centi-mètres")
        assertTrue(result.understood)
        assertEquals(3.12, result.largeurMeters!!, 0.001)
        assertNull(result.hauteurMeters)
        assertNull(result.longueurMeters)
    }

    @Test
    fun `spoken french words from vosk offline model`() {
        val result = FrenchDimensionInterpreter.interpret(
            "la pièce a une hauteur de deux virgule cinq mètres et largeur trois cent douze centimètres"
        )
        assertTrue(result.understood)
        assertEquals(2.5, result.hauteurMeters!!, 0.001)
        assertEquals(3.12, result.largeurMeters!!, 0.001)
    }

    @Test
    fun `compound french meter expression`() {
        val result = FrenchDimensionInterpreter.interpret("longueur quatre mètres cinquante")
        assertTrue(result.understood)
        assertEquals(4.5, result.longueurMeters!!, 0.001)
    }

    @Test
    fun `value before dimension keyword order`() {
        val result = FrenchDimensionInterpreter.interpret("La pièce fait 4,2 mètres de longueur et 250 cm de hauteur")
        assertTrue(result.understood)
        assertEquals(4.2, result.longueurMeters!!, 0.001)
        assertEquals(2.5, result.hauteurMeters!!, 0.001)
    }

    @Test
    fun `unrecognized utterance returns understood false and french help`() {
        val result = FrenchDimensionInterpreter.interpret("bonjour il fait beau sur le chantier")
        assertFalse(result.understood)
        assertNull(result.hauteurMeters)
        assertNull(result.largeurMeters)
        assertNull(result.longueurMeters)
        assertNull(result.nomChantier)
        assertNull(result.prixAuM2Eur)
        assertTrue(result.confirmationSpeechFr.contains("pas compris", ignoreCase = true))
    }

    @Test
    fun `extracts alphanumeric chantier name and floating point price per sqm`() {
        val result = FrenchDimensionInterpreter.interpret(
            "Chantier Villa Martin 12B, hauteur 2,5 mètres, largeur 3 mètres, longueur 4 mètres, prix 48,50 euros par mètre carré"
        )
        assertTrue(result.understood)
        assertEquals("Villa Martin 12B", result.nomChantier)
        assertEquals(2.5, result.hauteurMeters!!, 0.001)
        assertEquals(3.0, result.largeurMeters!!, 0.001)
        assertEquals(4.0, result.longueurMeters!!, 0.001)
        assertEquals(48.5, result.prixAuM2Eur!!, 0.001)
    }

    @Test
    fun `extracts spoken french floating price and euro cents`() {
        val result = FrenchDimensionInterpreter.interpret("Tarif quarante cinq euros cinquante du mètre carré")
        assertTrue(result.understood)
        assertEquals(45.5, result.prixAuM2Eur!!, 0.001)
    }

    @Test
    fun `regression - longueur sept cent quatre-vingt-neuf cm parses as 789 cm and 7,89 m`() {
        val result = FrenchDimensionInterpreter.interpret("longueur sept cent quatre-vingt-neuf cm")
        assertTrue(result.understood)
        assertEquals(7.89, result.longueurMeters!!, 0.001)
        assertTrue(result.confirmationSpeechFr.contains("789 centimètres"))
        assertTrue(result.confirmationSpeechFr.contains("7 virgule 89 mètres"))
    }

    @Test
    fun `parses french 70 to 99 numbers accurately with or without hyphens`() {
        val r80 = FrenchDimensionInterpreter.interpret("largeur quatre-vingts cm")
        assertEquals(0.80, r80.largeurMeters!!, 0.001)

        val r85Space = FrenchDimensionInterpreter.interpret("hauteur deux mètres quatre vingt cinq")
        assertEquals(2.85, r85Space.hauteurMeters!!, 0.001)

        val r99 = FrenchDimensionInterpreter.interpret("longueur quatre-vingt-dix-neuf cm")
        assertEquals(0.99, r99.longueurMeters!!, 0.001)

        val r75 = FrenchDimensionInterpreter.interpret("hauteur soixante-quinze cm")
        assertEquals(0.75, r75.hauteurMeters!!, 0.001)

        val r289 = FrenchDimensionInterpreter.interpret("longueur deux virgule quatre-vingt-neuf mètres")
        assertEquals(2.89, r289.longueurMeters!!, 0.001)
    }

    @Test
    fun `formats meters and centimeters without floating-point truncation`() {
        assertEquals("4,56", FrenchFormatters.formatMetersForDisplay(4.56))
        assertEquals("456", FrenchFormatters.formatCentimetersForDisplay(4.56))

        assertEquals("1,13", FrenchFormatters.formatMetersForDisplay(1.13))
        assertEquals("113", FrenchFormatters.formatCentimetersForDisplay(1.13))

        assertEquals("2,05", FrenchFormatters.formatMetersForDisplay(2.05))
        assertEquals("205", FrenchFormatters.formatCentimetersForDisplay(2.05))

        assertEquals("7,78", FrenchFormatters.formatMetersForDisplay(7.78))
        assertEquals("778", FrenchFormatters.formatCentimetersForDisplay(7.78))

        assertEquals("2,505", FrenchFormatters.formatMetersForDisplay(2.505))
        assertEquals("250,5", FrenchFormatters.formatCentimetersForDisplay(2.505))

        assertEquals("4", FrenchFormatters.formatMetersForDisplay(4.0))
        assertEquals("400", FrenchFormatters.formatCentimetersForDisplay(4.0))
    }

    @Test
    fun `regression - post-decimal filler article and trailing et longueur clause`() {
        val result = FrenchDimensionInterpreter.interpret(
            "largeur un virgule le vingt-trois mètres et longueur sept cent quatre-vingt-neuf cm"
        )
        assertTrue(result.understood)
        assertEquals(1.23, result.largeurMeters!!, 0.001)
        assertEquals(7.89, result.longueurMeters!!, 0.001)
        assertTrue(result.confirmationSpeechFr.contains("1 virgule 23 mètre"))
        assertTrue(result.confirmationSpeechFr.contains("789 centimètres"))
        assertTrue(result.confirmationSpeechFr.contains("7 virgule 89 mètres"))
    }

    @Test
    fun `regression - orphan value before et longueur does not steal next dimension`() {
        val result = FrenchDimensionInterpreter.interpret("23 mètres et longueur 4 mètres")
        assertTrue(result.understood)
        assertEquals(4.0, result.longueurMeters!!, 0.001)
        assertNull(result.hauteurMeters)
        assertNull(result.largeurMeters)
    }

    @Test
    fun `french measurement homophones work without altering chantier names`() {
        val r1 = FrenchDimensionInterpreter.interpret(
            "Chantier Rue Saint-Martin du Vin, auteur deux mettre saint, largeur vin-deux cm, longueur quatre-vin-neuf cm"
        )
        assertTrue(r1.understood)
        assertEquals("Rue Saint-Martin du Vin", r1.nomChantier)
        assertEquals(2.05, r1.hauteurMeters!!, 0.001)
        assertEquals(0.22, r1.largeurMeters!!, 0.001)
        assertEquals(0.89, r1.longueurMeters!!, 0.001)

        val r2 = FrenchDimensionInterpreter.interpret(
            "Chantier Maître Pierre, hauteur deux maître cinquante, largeur saint m'être vain, longueur ceint centimètres"
        )
        assertTrue(r2.understood)
        assertEquals("Maître Pierre", r2.nomChantier)
        assertEquals(2.5, r2.hauteurMeters!!, 0.001)
        assertEquals(5.2, r2.largeurMeters!!, 0.001)
        assertEquals(0.05, r2.longueurMeters!!, 0.001)

        val r3 = FrenchDimensionInterpreter.interpret("hauteur deux virgule saint mettre")
        assertTrue(r3.understood)
        assertEquals(2.5, r3.hauteurMeters!!, 0.001)

        val r4 = FrenchDimensionInterpreter.interpret("le vin de hauteur")
        assertFalse(r4.understood)
    }
}
