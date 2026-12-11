package be.sigmadelta.solwallet.ui

import java.io.File
import java.net.URI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SigmaDeltaLinkTest {
    @Test
    fun `the wordmark leads to sigmadelta dot be over https`() {
        val uri = URI(SIGMA_DELTA_URL)
        assertEquals("the link must be https", "https", uri.scheme)
        assertEquals("the link must be the Sigma Delta site", "sigmadelta.be", uri.host)
        assertEquals("no path, no tracking, no redirect host", "https://sigmadelta.be", SIGMA_DELTA_URL)
    }

    @Test
    fun `the footer wires the wordmark's click to the link and nowhere else`() {
        val footer = File("src/main/java/be/sigmadelta/solwallet/ui/HomeScreen.kt").readText()
        val wordmark = footer.substringAfter("R.drawable.sigma_delta_wordmark").substringBefore("Built by Sigma Delta")
        assertTrue("the wordmark image must be the click target", "clickable" in wordmark)
        assertTrue("the click must open the link through the URI handler", "openUri(SIGMA_DELTA_URL)" in wordmark)
        assertEquals("the footer is the only place the app opens a URI", 1, Regex("openUri\\(").findAll(footer).count())
    }
}
