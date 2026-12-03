package id.tugasku

import id.tugasku.core.Phones
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhonesTest {
    @Test fun localNumberGetsIndonesianCode() = assertEquals("6281234567890", Phones.toWhatsApp("0812-3456-7890"))
    @Test fun spacesAndPlusAreDropped() = assertEquals("6281234567890", Phones.toWhatsApp("+62 812 3456 7890"))
    @Test fun bareMobileNumber() = assertEquals("6281234567890", Phones.toWhatsApp("81234567890"))
    @Test fun alreadyInternational() = assertEquals("6281234567890", Phones.toWhatsApp("6281234567890"))
    @Test fun foreignNumberKeptWithPlus() = assertEquals("6591234567", Phones.toWhatsApp("+65 9123 4567"))
    @Test fun tooShortIsRejected() = assertNull(Phones.toWhatsApp("0812"))
    @Test fun lettersAreRejected() = assertNull(Phones.toWhatsApp("budi"))
}
